package com.resourceops.quota.dto;

import com.resourceops.common.enums.ResourceType;

public record QuotaResponse(
        Long id,
        Long teamId,
        ResourceType resourceType,
        long limitValue,
        long usedValue,
        long reservedValue,
        long availableValue,
        long version
) {
}
