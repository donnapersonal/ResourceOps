package com.resourceops.approval.policy;

import com.resourceops.common.enums.ResourceEnvironment;
import com.resourceops.common.enums.ResourceRequestStatus;
import com.resourceops.common.enums.ResourceType;
import com.resourceops.common.enums.Role;
import com.resourceops.common.exception.ApiException;
import com.resourceops.common.exception.ErrorCode;
import com.resourceops.resource.entity.ResourceRequest;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.ArrayList;
import java.util.List;

@Service
public class ApprovalPolicyService {

    public List<Role> requiredApprovalRoles(ResourceRequest request) {
        List<Role> roles = new ArrayList<>();
        roles.add(Role.TEAM_LEAD);
        if (requiresPlatformApproval(request)) {
            roles.add(Role.PLATFORM_ADMIN);
        }
        if (requiresSecurityApproval(request)) {
            roles.add(Role.SECURITY_ADMIN);
        }
        return roles;
    }

    public ResourceRequestStatus statusForPendingRole(Role role) {
        return switch (role) {
            case TEAM_LEAD -> ResourceRequestStatus.PENDING_APPROVAL;
            case PLATFORM_ADMIN -> ResourceRequestStatus.PENDING_PLATFORM_APPROVAL;
            case SECURITY_ADMIN -> ResourceRequestStatus.PENDING_SECURITY_APPROVAL;
            default -> throw new ApiException(ErrorCode.BAD_REQUEST, "Role cannot approve resource requests: " + role);
        };
    }

    public boolean requiresPlatformApproval(ResourceRequest request) {
        return request.getEnvironment() == ResourceEnvironment.PROD_LIKE
                || (request.getResourceType() == ResourceType.STORAGE_BUCKET && request.getRequestedAmount() >= 100)
                || (request.getResourceType() == ResourceType.DATABASE_SCHEMA && request.getRequestedAmount() >= 5);
    }

    public boolean requiresSecurityApproval(ResourceRequest request) {
        String reason = request.getReason() == null ? "" : request.getReason().toLowerCase(Locale.ROOT);
        return reason.contains("pii")
                || reason.contains("pci")
                || reason.contains("hipaa")
                || reason.contains("customer data")
                || reason.contains("sensitive");
    }
}
