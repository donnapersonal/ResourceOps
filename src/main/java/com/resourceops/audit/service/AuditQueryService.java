package com.resourceops.audit.service;

import com.resourceops.audit.service.dto.AuditLogResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AuditQueryService {

    private final AuditService auditService;

    public AuditQueryService(AuditService auditService) {
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> logsForResourceRequest(Long requestId) {
        return auditService.logsForResourceRequest(requestId).stream()
                .map(AuditLogMapper::toResponse)
                .toList();
    }
}
