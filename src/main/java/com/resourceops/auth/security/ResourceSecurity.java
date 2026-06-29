package com.resourceops.auth.security;

import com.resourceops.approval.service.ApprovalWorkflowService;
import com.resourceops.common.enums.Role;
import com.resourceops.provisioning.repository.ProvisioningTaskRepository;
import com.resourceops.resource.repository.ResourceInstanceRepository;
import com.resourceops.resource.repository.ResourceRequestRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component("resourceSecurity")
/**
 * Resource-level authorization used from @PreAuthorize expressions. This is intentionally
 * separate from role checks because team ownership matters for approvals and visibility.
 */
public class ResourceSecurity {

    private static final Set<Role> GLOBAL_READ_ROLES = Set.of(Role.PLATFORM_ADMIN, Role.AUDITOR, Role.SECURITY_ADMIN);

    private final ResourceRequestRepository resourceRequestRepository;
    private final ResourceInstanceRepository resourceInstanceRepository;
    private final ProvisioningTaskRepository provisioningTaskRepository;
    private final ApprovalWorkflowService approvalWorkflowService;

    public ResourceSecurity(
            ResourceRequestRepository resourceRequestRepository,
            ResourceInstanceRepository resourceInstanceRepository,
            ProvisioningTaskRepository provisioningTaskRepository,
            ApprovalWorkflowService approvalWorkflowService
    ) {
        this.resourceRequestRepository = resourceRequestRepository;
        this.resourceInstanceRepository = resourceInstanceRepository;
        this.provisioningTaskRepository = provisioningTaskRepository;
        this.approvalWorkflowService = approvalWorkflowService;
    }

    public boolean canViewRequest(Authentication authentication, Long requestId) {
        UserPrincipal principal = principal(authentication);
        if (principal == null) {
            return false;
        }
        if (GLOBAL_READ_ROLES.contains(principal.role())) {
            return true;
        }
        return resourceRequestRepository.findById(requestId)
                .map(request -> request.getRequester().getId().equals(principal.id())
                        || request.getTeam().getId().equals(principal.teamId()))
                .orElse(false);
    }

    public boolean canViewTeam(Authentication authentication, Long teamId) {
        UserPrincipal principal = principal(authentication);
        return principal != null && (GLOBAL_READ_ROLES.contains(principal.role()) || teamId.equals(principal.teamId()));
    }

    public boolean canApprove(Authentication authentication, Long requestId) {
        UserPrincipal principal = principal(authentication);
        if (principal == null) {
            return false;
        }
        return resourceRequestRepository.findById(requestId)
                .map(request -> {
                    if (!Set.of(
                            com.resourceops.common.enums.ResourceRequestStatus.PENDING_APPROVAL,
                            com.resourceops.common.enums.ResourceRequestStatus.PENDING_PLATFORM_APPROVAL,
                            com.resourceops.common.enums.ResourceRequestStatus.PENDING_SECURITY_APPROVAL
                    ).contains(request.getStatus())) {
                        return false;
                    }
                    return approvalWorkflowService.canApprove(request, principal.role(), principal.teamId());
                })
                .orElse(false);
    }

    public boolean canViewTask(Authentication authentication, Long taskId) {
        UserPrincipal principal = principal(authentication);
        if (principal == null) {
            return false;
        }
        if (GLOBAL_READ_ROLES.contains(principal.role())) {
            return true;
        }
        return provisioningTaskRepository.findById(taskId)
                .map(task -> task.getRequest().getTeam().getId().equals(principal.teamId()))
                .orElse(false);
    }

    public boolean canViewResource(Authentication authentication, Long resourceId) {
        UserPrincipal principal = principal(authentication);
        if (principal == null) {
            return false;
        }
        if (GLOBAL_READ_ROLES.contains(principal.role())) {
            return true;
        }
        return resourceInstanceRepository.findById(resourceId)
                .map(resource -> resource.getTeam().getId().equals(principal.teamId()))
                .orElse(false);
    }

    public boolean canDeprovision(Authentication authentication, Long resourceId) {
        UserPrincipal principal = principal(authentication);
        if (principal == null) {
            return false;
        }
        if (principal.role() == Role.PLATFORM_ADMIN) {
            return true;
        }
        if (principal.role() != Role.TEAM_LEAD) {
            return false;
        }
        return resourceInstanceRepository.findById(resourceId)
                .map(resource -> resource.getTeam().getId().equals(principal.teamId()))
                .orElse(false);
    }

    private UserPrincipal principal(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            return null;
        }
        return principal;
    }
}
