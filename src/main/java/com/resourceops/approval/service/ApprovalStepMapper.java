package com.resourceops.approval.service;

import com.resourceops.approval.dto.ApprovalStepResponse;
import com.resourceops.approval.entity.ApprovalStep;

public final class ApprovalStepMapper {

    private ApprovalStepMapper() {
    }

    public static ApprovalStepResponse toResponse(ApprovalStep step) {
        return new ApprovalStepResponse(
                step.getId(),
                step.getRequest().getId(),
                step.getApproverRole(),
                step.getStatus(),
                step.getSequenceOrder(),
                step.getAssignedTeam() == null ? null : step.getAssignedTeam().getId(),
                step.getApprover() == null ? null : step.getApprover().getId(),
                step.getApprover() == null ? null : step.getApprover().getEmail(),
                step.getDecisionReason(),
                step.getCreatedAt(),
                step.getDecidedAt()
        );
    }
}
