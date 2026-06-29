package com.resourceops.quota.controller;

import com.resourceops.common.enums.ResourceType;
import com.resourceops.quota.dto.QuotaResponse;
import com.resourceops.quota.dto.UpdateQuotaRequest;
import com.resourceops.quota.service.QuotaService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/teams/{teamId}/quotas")
public class QuotaController {

    private final QuotaService quotaService;

    public QuotaController(QuotaService quotaService) {
        this.quotaService = quotaService;
    }

    @GetMapping
    @PreAuthorize("@resourceSecurity.canViewTeam(authentication, #teamId)")
    public ResponseEntity<List<QuotaResponse>> getTeamQuotas(@PathVariable Long teamId) {
        return ResponseEntity.ok(quotaService.quotasForTeam(teamId));
    }

    @PutMapping("/{resourceType}")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    public ResponseEntity<QuotaResponse> updateQuota(
            @PathVariable Long teamId,
            @PathVariable ResourceType resourceType,
            @Valid @RequestBody UpdateQuotaRequest request
    ) {
        return ResponseEntity.ok(quotaService.updateQuota(teamId, resourceType, request.limitValue()));
    }
}
