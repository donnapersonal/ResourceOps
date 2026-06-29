package com.resourceops.kafka.event;

import com.resourceops.common.enums.ResourceType;

public record DeprovisionRequestedEvent(
        Long resourceInstanceId,
        Long requestId,
        Long teamId,
        ResourceType resourceType,
        String resourceName
) {
}
