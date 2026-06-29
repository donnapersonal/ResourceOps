package com.resourceops.resource.controller;

import com.resourceops.resource.dto.ResourceRequestResponse;
import com.resourceops.resource.service.ResourceRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/teams/{teamId}/resource-requests")
public class TeamResourceRequestController {

    private final ResourceRequestService resourceRequestService;

    public TeamResourceRequestController(ResourceRequestService resourceRequestService) {
        this.resourceRequestService = resourceRequestService;
    }

    @GetMapping
    @PreAuthorize("@resourceSecurity.canViewTeam(authentication, #teamId)")
    public ResponseEntity<List<ResourceRequestResponse>> teamRequests(@PathVariable Long teamId) {
        return ResponseEntity.ok(resourceRequestService.teamRequests(teamId));
    }
}
