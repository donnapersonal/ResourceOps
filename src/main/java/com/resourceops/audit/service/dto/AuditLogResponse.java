package com.resourceops.audit.service.dto;

import com.resourceops.common.enums.AuditAction;

import java.time.Instant;

public record AuditLogResponse(
        Long id,
        Long actorId,
        String actorEmail,
        AuditAction action,
        String targetType,
        Long targetId,
        String oldStatus,
        String newStatus,
        String reason,
        Instant createdAt
) {
}
