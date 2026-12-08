package com.example.svgmanager.dto.response;

import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Realtime session and device presence summary (API V2)")
public record SessionSummaryV2Response(
        long totalUsers,
        long onlineUsers,
        long offlineUsers,
        long authenticatedUsers,
        long loggedOutUsers,
        long expiredUsers,
        long unknownUsers,
        long neverLoggedInUsers,
        long activeDevices,
        long revokedDevices,
        long onlineDevices,
        long offlineDevices,
        long activeSessionsCount,
        long webActiveSessionsCount,
        long cuttingAppActiveSessionsCount,
        boolean keycloakVerified,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime checkedAt,
        long onlineTimeoutSeconds,
        long heartbeatIntervalSeconds
) {
}
