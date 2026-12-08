package com.example.svgmanager.dto.response;

import com.example.svgmanager.entity.UserSessionEvent;
import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Structured login, logout, session, and device event record (API V2)")
public record LoginSessionEventResponse(
        Long id,
        Long userId,
        String username,
        String role,
        Long dealerId,
        String dealerName,
        String clientType,
        String clientVersion,
        String deviceId,
        Long deviceRegId,
        String deviceName,
        String sessionId,
        String eventType,
        String result,
        String errorCode,
        String ipAddress,
        String details,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime createdAt
) {
    public static LoginSessionEventResponse from(UserSessionEvent e) {
        return new LoginSessionEventResponse(
                e.getId(),
                e.getUserId(),
                e.getUsername(),
                e.getRole(),
                e.getDealerId(),
                e.getDealerName(),
                e.getClientType(),
                e.getClientVersion(),
                e.getDeviceId(),
                e.getDeviceRegId(),
                e.getDeviceName(),
                e.getSessionId(),
                e.getEventType(),
                e.getResult(),
                e.getErrorCode(),
                e.getIpAddress(),
                e.getDetails(),
                e.getCreatedAt()
        );
    }
}
