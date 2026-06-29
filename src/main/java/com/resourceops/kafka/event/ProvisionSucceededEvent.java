package com.resourceops.kafka.event;

import com.resourceops.common.enums.ResourceType;

public record ProvisionSucceededEvent(
        Long taskId,
        Long requestId,
        Long resourceInstanceId,
        Long teamId,
        ResourceType resourceType,
        String resourceName,
        String endpoint
) {
}
