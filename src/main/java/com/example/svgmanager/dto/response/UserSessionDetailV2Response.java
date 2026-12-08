package com.example.svgmanager.dto.response;

import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Detailed realtime session and device state for a user")
public record UserSessionDetailV2Response(
        Long userId,
        String username,
        String fullName,
        String role,
        Long dealerId,
        String dealerName,
        boolean enabled,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime lastLoginAt,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime lastLogoutAt,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime lastSeenAt,
        String sessionStatus,
        String presenceStatus,
        boolean keycloakVerified,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime checkedAt,
        int activeSessionCount,
        List<KeycloakSessionInfo> activeSessions,
        List<SystemDeviceResponse> devices
) {
}
