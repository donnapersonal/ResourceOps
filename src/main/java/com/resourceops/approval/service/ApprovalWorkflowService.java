package com.resourceops.approval.service;

import com.resourceops.approval.dto.ApprovalStepResponse;
import com.resourceops.approval.entity.ApprovalStep;
import com.resourceops.approval.policy.ApprovalPolicyService;
import com.resourceops.approval.repository.ApprovalStepRepository;
import com.resourceops.audit.service.AuditService;
import com.resourceops.common.enums.ApprovalStepStatus;
import com.resourceops.common.enums.AuditAction;
import com.resourceops.common.enums.ResourceRequestStatus;
import com.resourceops.common.enums.Role;
import com.resourceops.common.exception.ApiException;
import com.resourceops.common.exception.ErrorCode;
import com.resourceops.resource.entity.ResourceRequest;
import com.resourceops.user.entity.UserAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class ApprovalWorkflowService {

    private final ApprovalStepRepository approvalStepRepository;
    private final ApprovalPolicyService approvalPolicyService;
    private final AuditService auditService;
    private final Clock clock;

    public ApprovalWorkflowService(
            ApprovalStepRepository approvalStepRepository,
            ApprovalPolicyService approvalPolicyService,
            AuditService auditService,
            Clock clock
    ) {
        this.approvalStepRepository = approvalStepRepository;
        this.approvalPolicyService = approvalPolicyService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public ResourceRequestStatus initializeSteps(ResourceRequest request) {
        if (!approvalStepRepository.existsByRequestId(request.getId())) {
            Instant now = Instant.now(clock);
            List<Role> roles = approvalPolicyService.requiredApprovalRoles(request);
            for (int i = 0; i < roles.size(); i++) {
                Role role = roles.get(i);
                ApprovalStep step = approvalStepRepository.save(new ApprovalStep(
                        request,
                        role,
                        i + 1,
                        role == Role.TEAM_LEAD ? request.getTeam() : null,
                        now
                ));
                auditService.record(null, AuditAction.APPROVAL_STEP_CREATED, AuditService.TARGET_RESOURCE_REQUEST,
                        request.getId(), null, role.name(), "Approval step " + step.getSequenceOrder() + " created");
            }
        }
        return currentPendingStatus(request);
    }

    @Transactional(readOnly = true)
    public boolean canApprove(ResourceRequest request, UserAccount actor) {
        return currentPendingStep(request)
                .map(step -> canActorApproveStep(step, actor))
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public boolean canApprove(ResourceRequest request, Role role, Long teamId) {
        return currentPendingStep(request)
                .map(step -> canRoleApproveStep(step, role, teamId))
                .orElse(false);
    }

    @Transactional
    public ResourceRequestStatus approveCurrentStep(ResourceRequest request, UserAccount actor, String reason) {
        ApprovalStep step = currentPendingStep(request)
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_STATE, "No pending approval step"));
        if (!canActorApproveStep(step, actor)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "User cannot approve the current approval step");
        }

        Instant now = Instant.now(clock);
        step.setStatus(ApprovalStepStatus.APPROVED);
        step.setApprover(actor);
        step.setDecisionReason(reason);
        step.setDecidedAt(now);
        auditService.record(actor, AuditAction.APPROVAL_STEP_APPROVED, AuditService.TARGET_RESOURCE_REQUEST,
                request.getId(), ApprovalStepStatus.PENDING.name(), ApprovalStepStatus.APPROVED.name(),
                step.getApproverRole() + " approval completed");
        return currentPendingStatus(request);
    }

    @Transactional
    public void rejectCurrentStep(ResourceRequest request, UserAccount actor, String reason) {
        ApprovalStep step = currentPendingStep(request)
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_STATE, "No pending approval step"));
        if (!canActorApproveStep(step, actor)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "User cannot reject the current approval step");
        }
        Instant now = Instant.now(clock);
        step.setStatus(ApprovalStepStatus.REJECTED);
        step.setApprover(actor);
        step.setDecisionReason(reason);
        step.setDecidedAt(now);
        auditService.record(actor, AuditAction.APPROVAL_STEP_REJECTED, AuditService.TARGET_RESOURCE_REQUEST,
                request.getId(), ApprovalStepStatus.PENDING.name(), ApprovalStepStatus.REJECTED.name(), reason);
    }

    @Transactional(readOnly = true)
    public List<ApprovalStepResponse> stepsForRequest(Long requestId) {
        return approvalStepRepository.findByRequestIdOrderBySequenceOrderAsc(requestId).stream()
                .map(ApprovalStepMapper::toResponse)
                .toList();
    }

    private ResourceRequestStatus currentPendingStatus(ResourceRequest request) {
        return currentPendingStep(request)
                .map(step -> approvalPolicyService.statusForPendingRole(step.getApproverRole()))
                .orElse(ResourceRequestStatus.APPROVED);
    }

    private java.util.Optional<ApprovalStep> currentPendingStep(ResourceRequest request) {
        return approvalStepRepository.findFirstByRequestIdAndStatusOrderBySequenceOrderAsc(
                request.getId(),
                ApprovalStepStatus.PENDING
        );
    }

    private boolean canActorApproveStep(ApprovalStep step, UserAccount actor) {
        Long teamId = actor.getTeam() == null ? null : actor.getTeam().getId();
        return canRoleApproveStep(step, actor.getRole(), teamId);
    }

    private boolean canRoleApproveStep(ApprovalStep step, Role role, Long teamId) {
        if (role != step.getApproverRole()) {
            return false;
        }
        if (step.getApproverRole() == Role.TEAM_LEAD) {
            return teamId != null && step.getAssignedTeam() != null
                    && teamId.equals(step.getAssignedTeam().getId());
        }
        return true;
    }
}
