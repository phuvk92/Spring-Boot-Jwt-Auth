package com.example.svgmanager.dto.response;

import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Active Keycloak session snapshot")
public record KeycloakSessionInfo(
        String sessionId,
        String keycloakUserId,
        String username,
        String clientId,
        String clientType,
        String ipAddress,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime startedAt,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime lastAccessAt,
        boolean rememberMe,
        boolean offline
) {
}
