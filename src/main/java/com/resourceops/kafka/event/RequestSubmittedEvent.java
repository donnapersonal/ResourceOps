package com.resourceops.kafka.event;

import com.resourceops.common.enums.ResourceEnvironment;
import com.resourceops.common.enums.ResourceType;

import java.time.Instant;

public record RequestSubmittedEvent(
        Long requestId,
        Long requesterId,
        Long teamId,
        ResourceType resourceType,
        String resourceName,
        ResourceEnvironment environment,
        long requestedAmount,
        Instant expiresAt
) {
}
