package com.resourceops.common.response;

import java.time.Instant;
import java.util.List;

public record ErrorResponse(
        Instant timestamp,
        String code,
        String message,
        List<String> details
) {
}
