package com.resourceops.provisioning.controller;

import com.resourceops.auth.security.UserPrincipal;
import com.resourceops.provisioning.dto.ProvisioningTaskResponse;
import com.resourceops.provisioning.service.ProvisioningTaskService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/provisioning-tasks")
public class ProvisioningTaskController {

    private final ProvisioningTaskService provisioningTaskService;

    public ProvisioningTaskController(ProvisioningTaskService provisioningTaskService) {
        this.provisioningTaskService = provisioningTaskService;
    }

    @GetMapping("/{taskId}")
    @PreAuthorize("@resourceSecurity.canViewTask(authentication, #taskId)")
    public ResponseEntity<ProvisioningTaskResponse> get(@PathVariable Long taskId) {
        return ResponseEntity.ok(provisioningTaskService.get(taskId));
    }

    @PostMapping("/{taskId}/retry")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    public ResponseEntity<ProvisioningTaskResponse> retry(
            @PathVariable Long taskId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(provisioningTaskService.retry(taskId, principal.id()));
    }
}
