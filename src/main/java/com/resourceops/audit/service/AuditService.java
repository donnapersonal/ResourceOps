package com.resourceops.audit.service;

import com.resourceops.audit.entity.AuditLog;
import com.resourceops.audit.repository.AuditLogRepository;
import com.resourceops.common.enums.AuditAction;
import com.resourceops.user.entity.UserAccount;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class AuditService {

    public static final String TARGET_RESOURCE_REQUEST = "RESOURCE_REQUEST";
    public static final String TARGET_PROVISIONING_TASK = "PROVISIONING_TASK";
    public static final String TARGET_RESOURCE_INSTANCE = "RESOURCE_INSTANCE";
    public static final String TARGET_QUOTA = "QUOTA";

    private final AuditLogRepository auditLogRepository;
    private final Clock clock;

    public AuditService(AuditLogRepository auditLogRepository, Clock clock) {
        this.auditLogRepository = auditLogRepository;
        this.clock = clock;
    }

    public AuditLog record(
            UserAccount actor,
            AuditAction action,
            String targetType,
            Long targetId,
            String oldStatus,
            String newStatus,
            String reason
    ) {
        return auditLogRepository.save(new AuditLog(
                actor,
                action,
                targetType,
                targetId,
                oldStatus,
                newStatus,
                reason,
                Instant.now(clock)
        ));
    }

    public List<AuditLog> logsForResourceRequest(Long requestId) {
        return auditLogRepository.findByTargetTypeAndTargetIdOrderByCreatedAtAsc(TARGET_RESOURCE_REQUEST, requestId);
    }
}
