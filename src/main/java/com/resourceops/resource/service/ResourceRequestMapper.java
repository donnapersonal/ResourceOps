package com.resourceops.resource.service;

import com.resourceops.resource.dto.ResourceInstanceResponse;
import com.resourceops.resource.dto.ResourceRequestResponse;
import com.resourceops.resource.entity.ResourceInstance;
import com.resourceops.resource.entity.ResourceRequest;

public final class ResourceRequestMapper {

    private ResourceRequestMapper() {
    }

    public static ResourceRequestResponse toResponse(ResourceRequest request) {
        return new ResourceRequestResponse(
                request.getId(),
                request.getRequester().getId(),
                request.getRequester().getEmail(),
                request.getTeam().getId(),
                request.getTeam().getName(),
                request.getResourceType(),
                request.getResourceName(),
                request.getEnvironment(),
                request.getRequestedAmount(),
                request.getReason(),
                request.getStatus(),
                request.getExpiresAt(),
                request.getCreatedAt(),
                request.getUpdatedAt(),
                request.getVersion()
        );
    }

    public static ResourceInstanceResponse toResponse(ResourceInstance instance) {
        return new ResourceInstanceResponse(
                instance.getId(),
                instance.getRequest().getId(),
                instance.getTeam().getId(),
                instance.getResourceType(),
                instance.getResourceName(),
                instance.getEndpoint(),
                instance.getStatus(),
                instance.getCreatedAt(),
                instance.getExpiresAt(),
                instance.getDeletedAt()
        );
    }
}
