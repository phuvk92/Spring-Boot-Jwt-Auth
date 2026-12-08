package com.example.svgmanager.dto.response;

import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Heartbeat acknowledgment and current presence status")
public record HeartbeatResponse(
        String status,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime serverTime,
        String sessionStatus,
        String presenceStatus,
        long heartbeatIntervalSeconds,
        long onlineTimeoutSeconds,
        boolean throttled
) {
}
