package com.example.svgmanager.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Thống kê thiết bị & phiên realtime trên đầu trang Quản lý thiết bị — GET /api/devices/stats (F-57).
 */
@Schema(description = "Thống kê thiết bị toàn hệ thống")
public record DeviceStatsResponse(
        @Schema(description = "Máy ACTIVE có lastSeenAt trong 15 phút gần nhất", example = "286")
        long activeNow,

        @Schema(description = "Tổng số máy ACTIVE", example = "648")
        long registered,

        @Schema(description = "Số tài khoản có số máy ACTIVE >= số máy tối đa", example = "3")
        long usersAtLimit,

        @Schema(description = "Máy ACTIVE không thấy quá 30 ngày (gợi ý gỡ để nhả chỗ)", example = "11")
        long staleDevices,

        @Schema(description = "Máy ACTIVE có phiên AUTHENTICATED và heartbeat/request trong ngưỡng online", example = "4")
        long onlineNow,

        @Schema(description = "Tổng số phiên Keycloak đang hiệu lực trên các thiết bị", example = "5")
        long activeSessions,

        @Schema(description = "Số tài khoản đang ONLINE realtime (Web + App cắt)", example = "4")
        long onlineUsers,

        @Schema(description = "Tổng số máy REVOKED", example = "2")
        long revokedDevices
) {
    public DeviceStatsResponse(long activeNow, long registered, long usersAtLimit, long staleDevices) {
        this(activeNow, registered, usersAtLimit, staleDevices, 0L, 0L, 0L, 0L);
    }
}
