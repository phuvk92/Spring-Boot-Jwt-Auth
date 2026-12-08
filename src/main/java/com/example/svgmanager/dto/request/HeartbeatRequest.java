package com.example.svgmanager.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Client heartbeat payload for online presence tracking")
public record HeartbeatRequest(
        @Schema(description = "Client type: WEB | CUTTING_APP", example = "WEB")
        String clientType,

        @Schema(description = "Client software version", example = "2.4.0")
        String clientVersion,

        @Schema(description = "Device identifier (required for Cutting App heartbeat)")
        @JsonAlias({"deviceId", "device_id", "deviceName", "device_name", "thietBi"})
        String device,

        @Schema(description = "Client IP address")
        @JsonAlias({"ip", "ip_address", "diaChiIp"})
        String ipAddress,

        @Schema(description = "Operating system / platform")
        String platform
) {
    public HeartbeatRequest() {
        this(null, null, null, null, null);
    }
}
