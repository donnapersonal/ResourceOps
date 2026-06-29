package com.resourceops.quota.dto;

import jakarta.validation.constraints.PositiveOrZero;

public record UpdateQuotaRequest(
        @PositiveOrZero long limitValue
) {
}
