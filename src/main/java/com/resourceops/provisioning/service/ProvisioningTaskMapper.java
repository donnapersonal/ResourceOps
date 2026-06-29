package com.resourceops.provisioning.service;

import com.resourceops.provisioning.dto.ProvisioningTaskResponse;
import com.resourceops.provisioning.entity.ProvisioningTask;

public final class ProvisioningTaskMapper {

    private ProvisioningTaskMapper() {
    }

    public static ProvisioningTaskResponse toResponse(ProvisioningTask task) {
        return new ProvisioningTaskResponse(
                task.getId(),
                task.getRequest().getId(),
                task.getResourceType(),
                task.getStatus(),
                task.getRetryCount(),
                task.getMaxRetry(),
                task.getIdempotencyKey(),
                task.getLastError(),
                task.getCreatedAt(),
                task.getUpdatedAt(),
                task.getVersion()
        );
    }
}
