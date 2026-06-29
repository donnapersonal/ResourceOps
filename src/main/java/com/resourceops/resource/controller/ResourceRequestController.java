package com.resourceops.resource.controller;

import com.resourceops.auth.security.UserPrincipal;
import com.resourceops.resource.dto.CreateResourceRequest;
import com.resourceops.resource.dto.DecisionRequest;
import com.resourceops.resource.dto.ResourceRequestResponse;
import com.resourceops.resource.service.ResourceRequestService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/resource-requests")
public class ResourceRequestController {

    private final ResourceRequestService resourceRequestService;

    public ResourceRequestController(ResourceRequestService resourceRequestService) {
        this.resourceRequestService = resourceRequestService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('DEVELOPER','TEAM_LEAD','PLATFORM_ADMIN')")
    public ResponseEntity<ResourceRequestResponse> create(
            @Valid @RequestBody CreateResourceRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(resourceRequestService.create(request, principal.id()));
    }

    @GetMapping("/{requestId}")
    @PreAuthorize("@resourceSecurity.canViewRequest(authentication, #requestId)")
    public ResponseEntity<ResourceRequestResponse> get(@PathVariable Long requestId) {
        return ResponseEntity.ok(resourceRequestService.get(requestId));
    }

    @GetMapping("/my")
    @PreAuthorize("hasAnyRole('DEVELOPER','TEAM_LEAD','PLATFORM_ADMIN')")
    public ResponseEntity<List<ResourceRequestResponse>> my(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(resourceRequestService.myRequests(principal.id()));
    }

    @PostMapping("/{requestId}/submit")
    @PreAuthorize("@resourceSecurity.canViewRequest(authentication, #requestId)")
    public ResponseEntity<ResourceRequestResponse> submit(
            @PathVariable Long requestId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(resourceRequestService.submit(requestId, principal.id()));
    }

    @PostMapping("/{requestId}/approve")
    @PreAuthorize("@resourceSecurity.canApprove(authentication, #requestId)")
    public ResponseEntity<ResourceRequestResponse> approve(
            @PathVariable Long requestId,
            @Valid @RequestBody(required = false) DecisionRequest decision,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        String reason = decision == null ? null : decision.reason();
        return ResponseEntity.ok(resourceRequestService.approve(requestId, principal.id(), reason));
    }

    @PostMapping("/{requestId}/reject")
    @PreAuthorize("@resourceSecurity.canApprove(authentication, #requestId)")
    public ResponseEntity<ResourceRequestResponse> reject(
            @PathVariable Long requestId,
            @Valid @RequestBody(required = false) DecisionRequest decision,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        String reason = decision == null ? null : decision.reason();
        return ResponseEntity.ok(resourceRequestService.reject(requestId, principal.id(), reason));
    }

    @PostMapping("/{requestId}/cancel")
    @PreAuthorize("@resourceSecurity.canViewRequest(authentication, #requestId)")
    public ResponseEntity<ResourceRequestResponse> cancel(
            @PathVariable Long requestId,
            @Valid @RequestBody(required = false) DecisionRequest decision,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        String reason = decision == null ? null : decision.reason();
        return ResponseEntity.ok(resourceRequestService.cancel(requestId, principal.id(), reason));
    }
}
