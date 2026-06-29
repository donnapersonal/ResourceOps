package com.resourceops.resource.service;

import com.resourceops.approval.service.ApprovalWorkflowService;
import com.resourceops.audit.service.AuditService;
import com.resourceops.common.enums.AuditAction;
import com.resourceops.common.enums.ResourceRequestStatus;
import com.resourceops.common.exception.ApiException;
import com.resourceops.common.exception.ErrorCode;
import com.resourceops.kafka.event.KafkaTopics;
import com.resourceops.kafka.event.RequestSubmittedEvent;
import com.resourceops.outbox.service.OutboxService;
import com.resourceops.provisioning.service.ProvisioningTaskService;
import com.resourceops.quota.service.QuotaService;
import com.resourceops.resource.dto.CreateResourceRequest;
import com.resourceops.resource.dto.ResourceRequestResponse;
import com.resourceops.resource.entity.ResourceRequest;
import com.resourceops.resource.repository.ResourceRequestRepository;
import com.resourceops.resource.statemachine.ResourceRequestStateMachine;
import com.resourceops.user.entity.UserAccount;
import com.resourceops.user.repository.UserAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class ResourceRequestService {

    private static final Set<ResourceRequestStatus> NAME_BLOCKING_STATUSES = Set.of(
            ResourceRequestStatus.SUBMITTED,
            ResourceRequestStatus.PENDING_APPROVAL,
            ResourceRequestStatus.PENDING_PLATFORM_APPROVAL,
            ResourceRequestStatus.PENDING_SECURITY_APPROVAL,
            ResourceRequestStatus.APPROVED,
            ResourceRequestStatus.PROVISIONING,
            ResourceRequestStatus.ACTIVE
    );

    private final ResourceRequestRepository resourceRequestRepository;
    private final UserAccountRepository userAccountRepository;
    private final ResourceRequestStateMachine stateMachine;
    private final QuotaService quotaService;
    private final AuditService auditService;
    private final OutboxService outboxService;
    private final ApprovalWorkflowService approvalWorkflowService;
    private final ProvisioningTaskService provisioningTaskService;
    private final Clock clock;

    public ResourceRequestService(
            ResourceRequestRepository resourceRequestRepository,
            UserAccountRepository userAccountRepository,
            ResourceRequestStateMachine stateMachine,
            QuotaService quotaService,
            AuditService auditService,
            OutboxService outboxService,
            ApprovalWorkflowService approvalWorkflowService,
            ProvisioningTaskService provisioningTaskService,
            Clock clock
    ) {
        this.resourceRequestRepository = resourceRequestRepository;
        this.userAccountRepository = userAccountRepository;
        this.stateMachine = stateMachine;
        this.quotaService = quotaService;
        this.auditService = auditService;
        this.outboxService = outboxService;
        this.approvalWorkflowService = approvalWorkflowService;
        this.provisioningTaskService = provisioningTaskService;
        this.clock = clock;
    }

    @Transactional
    public ResourceRequestResponse create(CreateResourceRequest request, Long requesterId) {
        UserAccount requester = getUser(requesterId);
        if (requester.getTeam() == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "Requester must belong to a team");
        }

        String normalizedName = normalizeResourceName(request.resourceName());
        boolean nameInUse = resourceRequestRepository.existsByTeamIdAndResourceTypeAndResourceNameAndStatusIn(
                requester.getTeam().getId(),
                request.resourceType(),
                normalizedName,
                NAME_BLOCKING_STATUSES
        );
        if (nameInUse) {
            throw new ApiException(ErrorCode.CONFLICT, "A request or active resource already uses this name in the team");
        }

        Instant now = Instant.now(clock);
        ResourceRequestStatus initialStatus = request.saveAsDraft()
                ? ResourceRequestStatus.DRAFT
                : ResourceRequestStatus.SUBMITTED;
        ResourceRequest entity = new ResourceRequest(
                requester,
                request.resourceType(),
                normalizedName,
                request.environment(),
                request.requestedAmount(),
                request.reason(),
                request.expiresAt(),
                initialStatus,
                now
        );
        resourceRequestRepository.save(entity);
        auditService.record(requester, AuditAction.REQUEST_CREATED, AuditService.TARGET_RESOURCE_REQUEST,
                entity.getId(), null, entity.getStatus().name(), request.reason());

        if (!request.saveAsDraft()) {
            moveSubmittedToPendingApproval(entity, requester);
        }
        return ResourceRequestMapper.toResponse(entity);
    }

    @Transactional
    public ResourceRequestResponse submit(Long requestId, Long actorId) {
        UserAccount actor = getUser(actorId);
        ResourceRequest request = getRequest(requestId);
        if (!request.getRequester().getId().equals(actor.getId())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Only the requester can submit this draft");
        }
        stateMachine.assertTransition(request.getStatus(), ResourceRequestStatus.SUBMITTED);
        transition(request, ResourceRequestStatus.SUBMITTED, actor, AuditAction.REQUEST_SUBMITTED, "Draft submitted");
        moveSubmittedToPendingApproval(request, actor);
        return ResourceRequestMapper.toResponse(request);
    }

    @Transactional(readOnly = true)
    public ResourceRequestResponse get(Long requestId) {
        return ResourceRequestMapper.toResponse(getRequest(requestId));
    }

    @Transactional(readOnly = true)
    public List<ResourceRequestResponse> myRequests(Long requesterId) {
        return resourceRequestRepository.findByRequesterIdOrderByCreatedAtDesc(requesterId).stream()
                .map(ResourceRequestMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ResourceRequestResponse> teamRequests(Long teamId) {
        return resourceRequestRepository.findByTeamIdOrderByCreatedAtDesc(teamId).stream()
                .map(ResourceRequestMapper::toResponse)
                .toList();
    }

    @Transactional
    public ResourceRequestResponse approve(Long requestId, Long actorId, String reason) {
        UserAccount actor = getUser(actorId);
        ResourceRequest request = getRequest(requestId);
        ResourceRequestStatus next = approvalWorkflowService.approveCurrentStep(
                request,
                actor,
                reasonOrDefault(reason, "Approved")
        );
        transition(request, next, actor, AuditAction.REQUEST_APPROVED, reasonOrDefault(reason, "Approved"));
        if (next == ResourceRequestStatus.APPROVED) {
            provisioningTaskService.enqueueProvisioning(request, actor);
        }
        return ResourceRequestMapper.toResponse(request);
    }

    @Transactional
    public ResourceRequestResponse reject(Long requestId, Long actorId, String reason) {
        UserAccount actor = getUser(actorId);
        ResourceRequest request = getRequest(requestId);
        if (!Set.of(
                ResourceRequestStatus.PENDING_APPROVAL,
                ResourceRequestStatus.PENDING_PLATFORM_APPROVAL,
                ResourceRequestStatus.PENDING_SECURITY_APPROVAL
        ).contains(request.getStatus())) {
            throw new ApiException(ErrorCode.INVALID_STATE, "Only pending approval requests can be rejected");
        }
        approvalWorkflowService.rejectCurrentStep(request, actor, reasonOrDefault(reason, "Rejected"));
        transition(request, ResourceRequestStatus.REJECTED, actor, AuditAction.REQUEST_REJECTED, reasonOrDefault(reason, "Rejected"));
        quotaService.releaseReservation(request, actor, "Released quota after rejection");
        return ResourceRequestMapper.toResponse(request);
    }

    @Transactional
    public ResourceRequestResponse cancel(Long requestId, Long actorId, String reason) {
        UserAccount actor = getUser(actorId);
        ResourceRequest request = getRequest(requestId);
        if (!request.getRequester().getId().equals(actor.getId())) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Only the requester can cancel this request");
        }
        if (!Set.of(ResourceRequestStatus.DRAFT, ResourceRequestStatus.SUBMITTED, ResourceRequestStatus.PENDING_APPROVAL)
                .contains(request.getStatus())) {
            throw new ApiException(ErrorCode.INVALID_STATE, "Request can no longer be cancelled");
        }
        transition(request, ResourceRequestStatus.CANCELLED, actor, AuditAction.REQUEST_CANCELLED, reasonOrDefault(reason, "Cancelled"));
        quotaService.releaseReservation(request, actor, "Released quota after cancellation");
        return ResourceRequestMapper.toResponse(request);
    }

    public ResourceRequest getRequest(Long requestId) {
        return resourceRequestRepository.findById(requestId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Resource request not found"));
    }

    private void moveSubmittedToPendingApproval(ResourceRequest request, UserAccount actor) {
        quotaService.reserve(request, actor);
        ResourceRequestStatus pendingStatus = approvalWorkflowService.initializeSteps(request);
        transition(request, pendingStatus, actor, AuditAction.REQUEST_SUBMITTED,
                "Submitted for approval");
        outboxService.createEvent(
                "RESOURCE_REQUEST",
                request.getId(),
                KafkaTopics.REQUEST_SUBMITTED,
                KafkaTopics.REQUEST_SUBMITTED,
                new RequestSubmittedEvent(
                        request.getId(),
                        request.getRequester().getId(),
                        request.getTeam().getId(),
                        request.getResourceType(),
                        request.getResourceName(),
                        request.getEnvironment(),
                        request.getRequestedAmount(),
                        request.getExpiresAt()
                )
        );
    }

    private void transition(ResourceRequest request, ResourceRequestStatus next, UserAccount actor, AuditAction action, String reason) {
        ResourceRequestStatus previous = request.getStatus();
        stateMachine.assertTransition(previous, next);
        request.setStatus(next);
        request.setUpdatedAt(Instant.now(clock));
        auditService.record(actor, action, AuditService.TARGET_RESOURCE_REQUEST,
                request.getId(), previous.name(), next.name(), reason);
    }

    private UserAccount getUser(Long userId) {
        return userAccountRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "User not found"));
    }

    private String normalizeResourceName(String rawName) {
        String normalized = rawName.trim().toLowerCase(Locale.ROOT);
        if (!normalized.matches("[a-z0-9][a-z0-9._-]{2,179}")) {
            throw new ApiException(ErrorCode.BAD_REQUEST,
                    "Resource name must be 3-180 chars and contain only lowercase letters, numbers, dot, dash, or underscore");
        }
        return normalized;
    }

    private String reasonOrDefault(String reason, String fallback) {
        return reason == null || reason.isBlank() ? fallback : reason;
    }
}
