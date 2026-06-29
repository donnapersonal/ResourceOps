package com.resourceops.provisioning.service;

import com.resourceops.audit.service.AuditService;
import com.resourceops.common.enums.AuditAction;
import com.resourceops.common.enums.ProvisioningTaskStatus;
import com.resourceops.common.enums.ResourceRequestStatus;
import com.resourceops.common.enums.Role;
import com.resourceops.common.exception.ApiException;
import com.resourceops.common.exception.ErrorCode;
import com.resourceops.kafka.event.KafkaTopics;
import com.resourceops.kafka.event.ProvisionRequestedEvent;
import com.resourceops.outbox.service.OutboxService;
import com.resourceops.provisioning.dto.ProvisioningTaskResponse;
import com.resourceops.provisioning.entity.ProvisioningTask;
import com.resourceops.provisioning.repository.ProvisioningTaskRepository;
import com.resourceops.quota.service.QuotaService;
import com.resourceops.resource.entity.ResourceRequest;
import com.resourceops.resource.repository.ResourceRequestRepository;
import com.resourceops.resource.statemachine.ResourceRequestStateMachine;
import com.resourceops.user.entity.UserAccount;
import com.resourceops.user.repository.UserAccountRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class ProvisioningTaskService {

    private final ProvisioningTaskRepository provisioningTaskRepository;
    private final ResourceRequestRepository resourceRequestRepository;
    private final UserAccountRepository userAccountRepository;
    private final ResourceRequestStateMachine stateMachine;
    private final QuotaService quotaService;
    private final AuditService auditService;
    private final OutboxService outboxService;
    private final Clock clock;
    private final int maxRetryAttempts;

    public ProvisioningTaskService(
            ProvisioningTaskRepository provisioningTaskRepository,
            ResourceRequestRepository resourceRequestRepository,
            UserAccountRepository userAccountRepository,
            ResourceRequestStateMachine stateMachine,
            QuotaService quotaService,
            AuditService auditService,
            OutboxService outboxService,
            Clock clock,
            @Value("${resourceops.provisioning.max-retry-attempts:3}") int maxRetryAttempts
    ) {
        this.provisioningTaskRepository = provisioningTaskRepository;
        this.resourceRequestRepository = resourceRequestRepository;
        this.userAccountRepository = userAccountRepository;
        this.stateMachine = stateMachine;
        this.quotaService = quotaService;
        this.auditService = auditService;
        this.outboxService = outboxService;
        this.clock = clock;
        this.maxRetryAttempts = maxRetryAttempts;
    }

    @Transactional(readOnly = true)
    public ProvisioningTaskResponse get(Long taskId) {
        return ProvisioningTaskMapper.toResponse(getTask(taskId));
    }

    @Transactional
    public ProvisioningTask enqueueProvisioning(ResourceRequest request, UserAccount actor) {
        boolean activeTaskExists = provisioningTaskRepository.existsByRequestIdAndStatusIn(
                request.getId(),
                List.of(ProvisioningTaskStatus.PENDING, ProvisioningTaskStatus.RUNNING, ProvisioningTaskStatus.RETRYING)
        );
        if (activeTaskExists) {
            return provisioningTaskRepository.findFirstByRequestIdOrderByCreatedAtDesc(request.getId())
                    .orElseThrow(() -> new ApiException(ErrorCode.INTERNAL_ERROR, "Provisioning task lookup failed"));
        }

        Instant now = Instant.now(clock);
        String idempotencyKey = "resource-request-" + request.getId();
        ProvisioningTask task = provisioningTaskRepository.save(new ProvisioningTask(request, maxRetryAttempts, idempotencyKey, now));
        auditService.record(actor, AuditAction.PROVISIONING_STARTED, AuditService.TARGET_PROVISIONING_TASK,
                task.getId(), null, task.getStatus().name(), "Provisioning task created");
        createProvisionRequestedOutbox(task);
        return task;
    }

    @Transactional
    public ProvisioningTaskResponse retry(Long taskId, Long actorId) {
        UserAccount actor = userAccountRepository.findById(actorId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "User not found"));
        if (actor.getRole() != Role.PLATFORM_ADMIN) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Only platform admins can retry failed provisioning tasks");
        }

        ProvisioningTask task = getTask(taskId);
        if (task.getStatus() != ProvisioningTaskStatus.FAILED) {
            throw new ApiException(ErrorCode.INVALID_STATE, "Only failed tasks can be retried");
        }
        ResourceRequest request = task.getRequest();
        if (request.getStatus() != ResourceRequestStatus.PROVISION_FAILED) {
            throw new ApiException(ErrorCode.INVALID_STATE, "Request is not in PROVISION_FAILED state");
        }

        quotaService.reserve(request, actor);
        stateMachine.assertTransition(request.getStatus(), ResourceRequestStatus.APPROVED);
        request.setStatus(ResourceRequestStatus.APPROVED);
        request.setUpdatedAt(Instant.now(clock));
        task.setStatus(ProvisioningTaskStatus.PENDING);
        task.setRetryCount(0);
        task.setLastError(null);
        task.setUpdatedAt(Instant.now(clock));
        auditService.record(actor, AuditAction.PROVISIONING_RETRIED, AuditService.TARGET_PROVISIONING_TASK,
                task.getId(), ProvisioningTaskStatus.FAILED.name(), ProvisioningTaskStatus.PENDING.name(),
                "Manual retry requested by platform admin");
        createProvisionRequestedOutbox(task);
        return ProvisioningTaskMapper.toResponse(task);
    }

    private void createProvisionRequestedOutbox(ProvisioningTask task) {
        ResourceRequest request = task.getRequest();
        outboxService.createEvent(
                "PROVISIONING_TASK",
                task.getId(),
                KafkaTopics.PROVISION_REQUESTED,
                KafkaTopics.PROVISION_REQUESTED,
                new ProvisionRequestedEvent(
                        task.getId(),
                        request.getId(),
                        request.getTeam().getId(),
                        request.getResourceType(),
                        request.getResourceName(),
                        task.getIdempotencyKey()
                )
        );
    }

    private ProvisioningTask getTask(Long taskId) {
        return provisioningTaskRepository.findById(taskId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Provisioning task not found"));
    }
}
