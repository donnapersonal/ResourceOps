package com.resourceops.resource.dto;

import com.resourceops.common.enums.ResourceInstanceStatus;
import com.resourceops.common.enums.ResourceType;

import java.time.Instant;

public record ResourceInstanceResponse(
        Long id,
        Long requestId,
        Long teamId,
        ResourceType resourceType,
        String resourceName,
        String endpoint,
        ResourceInstanceStatus status,
        Instant createdAt,
        Instant expiresAt,
        Instant deletedAt
) {
}
