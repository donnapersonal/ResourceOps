package com.resourceops.audit.service;

import com.resourceops.audit.service.dto.AuditLogResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/audit-logs")
public class AuditLogController {

    private final AuditQueryService auditQueryService;

    public AuditLogController(AuditQueryService auditQueryService) {
        this.auditQueryService = auditQueryService;
    }

    @GetMapping("/resource-requests/{requestId}")
    @PreAuthorize("hasAnyRole('AUDITOR','PLATFORM_ADMIN') or @resourceSecurity.canViewRequest(authentication, #requestId)")
    public ResponseEntity<List<AuditLogResponse>> logsForResourceRequest(@PathVariable Long requestId) {
        return ResponseEntity.ok(auditQueryService.logsForResourceRequest(requestId));
    }
}
