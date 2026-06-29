package com.resourceops.resource.controller;

import com.resourceops.auth.security.UserPrincipal;
import com.resourceops.resource.dto.DecisionRequest;
import com.resourceops.resource.dto.ResourceInstanceResponse;
import com.resourceops.resource.service.ResourceInstanceService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/resources")
public class ResourceInstanceController {

    private final ResourceInstanceService resourceInstanceService;

    public ResourceInstanceController(ResourceInstanceService resourceInstanceService) {
        this.resourceInstanceService = resourceInstanceService;
    }

    @GetMapping("/{resourceId}")
    @PreAuthorize("@resourceSecurity.canViewResource(authentication, #resourceId)")
    public ResponseEntity<ResourceInstanceResponse> get(@PathVariable Long resourceId) {
        return ResponseEntity.ok(resourceInstanceService.get(resourceId));
    }

    @PostMapping("/{resourceId}/deprovision")
    @PreAuthorize("@resourceSecurity.canDeprovision(authentication, #resourceId)")
    public ResponseEntity<ResourceInstanceResponse> deprovision(
            @PathVariable Long resourceId,
            @Valid @RequestBody(required = false) DecisionRequest decision,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        String reason = decision == null ? null : decision.reason();
        return ResponseEntity.ok(resourceInstanceService.requestDeprovision(resourceId, principal.id(), reason));
    }
}
