package com.resourceops.approval.dto;

import com.resourceops.common.enums.ApprovalStepStatus;
import com.resourceops.common.enums.Role;

import java.time.Instant;

public record ApprovalStepResponse(
        Long id,
        Long requestId,
        Role approverRole,
        ApprovalStepStatus status,
        int sequenceOrder,
        Long assignedTeamId,
        Long approverId,
        String approverEmail,
        String decisionReason,
        Instant createdAt,
        Instant decidedAt
) {
}
