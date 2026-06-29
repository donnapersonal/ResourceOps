package com.resourceops.audit.service;

import com.resourceops.audit.entity.AuditLog;
import com.resourceops.audit.service.dto.AuditLogResponse;

public final class AuditLogMapper {

    private AuditLogMapper() {
    }

    public static AuditLogResponse toResponse(AuditLog log) {
        return new AuditLogResponse(
                log.getId(),
                log.getActor() == null ? null : log.getActor().getId(),
                log.getActor() == null ? null : log.getActor().getEmail(),
                log.getAction(),
                log.getTargetType(),
                log.getTargetId(),
                log.getOldStatus(),
                log.getNewStatus(),
                log.getReason(),
                log.getCreatedAt()
        );
    }
}
