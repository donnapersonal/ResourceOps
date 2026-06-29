package com.resourceops.approval.controller;

import com.resourceops.approval.dto.ApprovalStepResponse;
import com.resourceops.approval.service.ApprovalWorkflowService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/resource-requests/{requestId}/approval-steps")
public class ApprovalStepController {

    private final ApprovalWorkflowService approvalWorkflowService;

    public ApprovalStepController(ApprovalWorkflowService approvalWorkflowService) {
        this.approvalWorkflowService = approvalWorkflowService;
    }

    @GetMapping
    @PreAuthorize("@resourceSecurity.canViewRequest(authentication, #requestId)")
    public ResponseEntity<List<ApprovalStepResponse>> steps(@PathVariable Long requestId) {
        return ResponseEntity.ok(approvalWorkflowService.stepsForRequest(requestId));
    }
}
