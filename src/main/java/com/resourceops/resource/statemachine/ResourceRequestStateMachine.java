package com.resourceops.resource.statemachine;

import com.resourceops.common.enums.ResourceRequestStatus;
import com.resourceops.common.exception.ApiException;
import com.resourceops.common.exception.ErrorCode;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

@Component
/**
 * Centralizes lifecycle rules so services cannot silently jump between workflow states.
 * Keeping this as code, rather than scattered if-statements, makes audit and review easier.
 */
public class ResourceRequestStateMachine {

    private final Map<ResourceRequestStatus, Set<ResourceRequestStatus>> transitions =
            new EnumMap<>(ResourceRequestStatus.class);

    public ResourceRequestStateMachine() {
        transitions.put(ResourceRequestStatus.DRAFT, EnumSet.of(ResourceRequestStatus.SUBMITTED, ResourceRequestStatus.CANCELLED));
        transitions.put(ResourceRequestStatus.SUBMITTED, EnumSet.of(ResourceRequestStatus.PENDING_APPROVAL, ResourceRequestStatus.CANCELLED));
        transitions.put(ResourceRequestStatus.PENDING_APPROVAL, EnumSet.of(
                ResourceRequestStatus.PENDING_PLATFORM_APPROVAL,
                ResourceRequestStatus.PENDING_SECURITY_APPROVAL,
                ResourceRequestStatus.APPROVED,
                ResourceRequestStatus.REJECTED,
                ResourceRequestStatus.CANCELLED
        ));
        transitions.put(ResourceRequestStatus.PENDING_PLATFORM_APPROVAL, EnumSet.of(
                ResourceRequestStatus.APPROVED,
                ResourceRequestStatus.REJECTED,
                ResourceRequestStatus.PENDING_SECURITY_APPROVAL
        ));
        transitions.put(ResourceRequestStatus.PENDING_SECURITY_APPROVAL, EnumSet.of(
                ResourceRequestStatus.APPROVED,
                ResourceRequestStatus.REJECTED
        ));
        transitions.put(ResourceRequestStatus.APPROVED, EnumSet.of(ResourceRequestStatus.PROVISIONING, ResourceRequestStatus.PROVISION_FAILED));
        transitions.put(ResourceRequestStatus.PROVISIONING, EnumSet.of(ResourceRequestStatus.ACTIVE, ResourceRequestStatus.PROVISION_FAILED));
        transitions.put(ResourceRequestStatus.ACTIVE, EnumSet.of(ResourceRequestStatus.EXPIRED, ResourceRequestStatus.DEPROVISIONING));
        transitions.put(ResourceRequestStatus.EXPIRED, EnumSet.of(ResourceRequestStatus.DEPROVISIONING));
        transitions.put(ResourceRequestStatus.DEPROVISIONING, EnumSet.of(ResourceRequestStatus.DELETED, ResourceRequestStatus.ACTIVE));
        transitions.put(ResourceRequestStatus.PROVISION_FAILED, EnumSet.of(ResourceRequestStatus.APPROVED, ResourceRequestStatus.CANCELLED));
        transitions.put(ResourceRequestStatus.REJECTED, EnumSet.noneOf(ResourceRequestStatus.class));
        transitions.put(ResourceRequestStatus.CANCELLED, EnumSet.noneOf(ResourceRequestStatus.class));
        transitions.put(ResourceRequestStatus.DELETED, EnumSet.noneOf(ResourceRequestStatus.class));
    }

    public void assertTransition(ResourceRequestStatus from, ResourceRequestStatus to) {
        if (!canTransition(from, to)) {
            throw new ApiException(ErrorCode.INVALID_STATE, "Invalid request status transition: " + from + " -> " + to);
        }
    }

    public boolean canTransition(ResourceRequestStatus from, ResourceRequestStatus to) {
        return transitions.getOrDefault(from, Set.of()).contains(to);
    }
}
