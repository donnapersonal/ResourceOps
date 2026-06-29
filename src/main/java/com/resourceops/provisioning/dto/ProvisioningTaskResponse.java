package com.resourceops.provisioning.dto;

import com.resourceops.common.enums.ProvisioningTaskStatus;
import com.resourceops.common.enums.ResourceType;

import java.time.Instant;

public record ProvisioningTaskResponse(
        Long id,
        Long requestId,
        ResourceType resourceType,
        ProvisioningTaskStatus status,
        int retryCount,
        int maxRetry,
        String idempotencyKey,
        String lastError,
        Instant createdAt,
        Instant updatedAt,
        long version
) {
}
