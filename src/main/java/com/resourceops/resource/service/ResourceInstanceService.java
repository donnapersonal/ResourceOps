package com.resourceops.resource.service;

import com.resourceops.audit.service.AuditService;
import com.resourceops.common.enums.AuditAction;
import com.resourceops.common.enums.ResourceInstanceStatus;
import com.resourceops.common.enums.ResourceRequestStatus;
import com.resourceops.common.exception.ApiException;
import com.resourceops.common.exception.ErrorCode;
import com.resourceops.kafka.event.DeprovisionRequestedEvent;
import com.resourceops.kafka.event.KafkaTopics;
import com.resourceops.outbox.service.OutboxService;
import com.resourceops.resource.dto.ResourceInstanceResponse;
import com.resourceops.resource.entity.ResourceInstance;
import com.resourceops.resource.entity.ResourceRequest;
import com.resourceops.resource.repository.ResourceInstanceRepository;
import com.resourceops.resource.statemachine.ResourceRequestStateMachine;
import com.resourceops.user.entity.UserAccount;
import com.resourceops.user.repository.UserAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Service
public class ResourceInstanceService {

    private final ResourceInstanceRepository resourceInstanceRepository;
    private final UserAccountRepository userAccountRepository;
    private final ResourceRequestStateMachine stateMachine;
    private final AuditService auditService;
    private final OutboxService outboxService;
    private final Clock clock;

    public ResourceInstanceService(
            ResourceInstanceRepository resourceInstanceRepository,
            UserAccountRepository userAccountRepository,
            ResourceRequestStateMachine stateMachine,
            AuditService auditService,
            OutboxService outboxService,
            Clock clock
    ) {
        this.resourceInstanceRepository = resourceInstanceRepository;
        this.userAccountRepository = userAccountRepository;
        this.stateMachine = stateMachine;
        this.auditService = auditService;
        this.outboxService = outboxService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public ResourceInstanceResponse get(Long resourceId) {
        return ResourceRequestMapper.toResponse(getInstance(resourceId));
    }

    @Transactional
    public ResourceInstanceResponse requestDeprovision(Long resourceId, Long actorId, String reason) {
        UserAccount actor = userAccountRepository.findById(actorId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "User not found"));
        ResourceInstance instance = getInstance(resourceId);
        markDeprovisionRequested(instance, actor, false, reason == null ? "Manual deprovision requested" : reason);
        return ResourceRequestMapper.toResponse(instance);
    }

    @Transactional
    public void requestSystemDeprovision(Long resourceId, String reason) {
        ResourceInstance instance = getInstance(resourceId);
        markDeprovisionRequested(instance, null, true, reason);
    }

    private void markDeprovisionRequested(ResourceInstance instance, UserAccount actor, boolean expired, String reason) {
        if (instance.getStatus() != ResourceInstanceStatus.ACTIVE) {
            throw new ApiException(ErrorCode.INVALID_STATE, "Only active resources can be deprovisioned");
        }
        ResourceRequest request = instance.getRequest();
        Instant now = Instant.now(clock);

        if (expired) {
            transitionRequest(request, ResourceRequestStatus.EXPIRED, actor, "Resource expired");
        }
        transitionRequest(request, ResourceRequestStatus.DEPROVISIONING, actor, reason);

        instance.setStatus(ResourceInstanceStatus.DEPROVISIONING);
        auditService.record(actor, AuditAction.DEPROVISION_REQUESTED, AuditService.TARGET_RESOURCE_INSTANCE,
                instance.getId(), ResourceInstanceStatus.ACTIVE.name(), ResourceInstanceStatus.DEPROVISIONING.name(), reason);
        request.setUpdatedAt(now);
        outboxService.createEvent(
                "RESOURCE_INSTANCE",
                instance.getId(),
                KafkaTopics.DEPROVISION_REQUESTED,
                KafkaTopics.DEPROVISION_REQUESTED,
                new DeprovisionRequestedEvent(
                        instance.getId(),
                        request.getId(),
                        request.getTeam().getId(),
                        request.getResourceType(),
                        request.getResourceName()
                )
        );
    }

    private void transitionRequest(ResourceRequest request, ResourceRequestStatus next, UserAccount actor, String reason) {
        ResourceRequestStatus previous = request.getStatus();
        stateMachine.assertTransition(previous, next);
        request.setStatus(next);
        request.setUpdatedAt(Instant.now(clock));
        auditService.record(actor, AuditAction.DEPROVISION_REQUESTED, AuditService.TARGET_RESOURCE_REQUEST,
                request.getId(), previous.name(), next.name(), reason);
    }

    private ResourceInstance getInstance(Long resourceId) {
        return resourceInstanceRepository.findById(resourceId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Resource instance not found"));
    }
}
