package com.resourceops.resource.dto;

import com.resourceops.common.enums.ResourceEnvironment;
import com.resourceops.common.enums.ResourceType;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record CreateResourceRequest(
        @NotNull ResourceType resourceType,
        @NotBlank @Size(max = 180) String resourceName,
        @NotNull ResourceEnvironment environment,
        @Positive long requestedAmount,
        @Future Instant expiresAt,
        @NotBlank @Size(max = 1000) String reason,
        boolean saveAsDraft
) {
}
