package com.example.svgmanager.dto.response;

import com.example.svgmanager.entity.UserDevice;
import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Máy đã đăng ký của một tài khoản (F-57)")
public record UserDeviceResponse(
        @Schema(description = "ID bản ghi đăng ký — dùng để gỡ máy") Long id,
        @Schema(description = "Định danh máy app gửi lên", example = "3f9a1c7e02b4-...") String deviceId,
        @Schema(description = "Tên máy app gửi lên", example = "XUONG-01") String name,
        @Schema(example = "Windows") String platform,
        @Schema(description = "ACTIVE | REVOKED") String status,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime firstSeenAt,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime lastSeenAt,
        String lastIp,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime revokedAt,
        String revokedBy,
        @Schema(description = "Máy đang gọi API này") boolean isCurrent,
        @Schema(description = "Trạng thái cấp phép thiết bị: ACTIVE | REVOKED") String deviceStatus,
        @Schema(description = "Trạng thái phiên: AUTHENTICATED | LOGGED_OUT | EXPIRED | REVOKED | UNKNOWN") String sessionStatus,
        @Schema(description = "Trạng thái online: ONLINE | OFFLINE | UNKNOWN") String presenceStatus,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime lastLogoutAt,
        String clientType,
        String clientVersion
) {
    public static UserDeviceResponse of(UserDevice d, String currentSessionId) {
        return of(d, currentSessionId, "UNKNOWN", "UNKNOWN");
    }

    public static UserDeviceResponse of(UserDevice d, String currentSessionId, String sessionStatus, String presenceStatus) {
        String devStatus = d.getStatus().name();
        return new UserDeviceResponse(
                d.getId(),
                d.getDeviceId(),
                d.getDeviceName(),
                d.getPlatform(),
                devStatus,
                d.getFirstSeenAt(),
                d.getLastSeenAt(),
                d.getLastIp(),
                d.getRevokedAt(),
                d.getRevokedBy(),
                currentSessionId != null && currentSessionId.equals(d.getKeycloakSessionId()),
                devStatus,
                sessionStatus,
                presenceStatus,
                d.getLastLogoutAt(),
                d.getClientType() != null ? d.getClientType() : "CUTTING_APP",
                d.getClientVersion()
        );
    }
}
