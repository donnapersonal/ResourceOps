package com.resourceops.resource.dto;

import com.resourceops.common.enums.ResourceEnvironment;
import com.resourceops.common.enums.ResourceRequestStatus;
import com.resourceops.common.enums.ResourceType;

import java.time.Instant;

public record ResourceRequestResponse(
        Long id,
        Long requesterId,
        String requesterEmail,
        Long teamId,
        String teamName,
        ResourceType resourceType,
        String resourceName,
        ResourceEnvironment environment,
        long requestedAmount,
        String reason,
        ResourceRequestStatus status,
        Instant expiresAt,
        Instant createdAt,
        Instant updatedAt,
        long version
) {
}
