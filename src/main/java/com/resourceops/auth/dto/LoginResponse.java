package com.resourceops.auth.dto;

import com.resourceops.common.enums.Role;

import java.time.Instant;

public record LoginResponse(
        String accessToken,
        String tokenType,
        Instant expiresAt,
        UserSummary user
) {
    public record UserSummary(Long id, String email, String displayName, Role role, Long teamId, String teamName) {
    }
}
