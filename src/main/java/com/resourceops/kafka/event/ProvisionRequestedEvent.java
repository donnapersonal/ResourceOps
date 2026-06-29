package com.resourceops.kafka.event;

import com.resourceops.common.enums.ResourceType;

public record ProvisionRequestedEvent(
        Long taskId,
        Long requestId,
        Long teamId,
        ResourceType resourceType,
        String resourceName,
        String idempotencyKey
) {
}
