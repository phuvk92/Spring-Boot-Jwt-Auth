package com.example.svgmanager.dto.response;

import com.example.svgmanager.entity.UserDevice;
import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * Một dòng danh sách thiết bị toàn hệ thống — GET /api/devices (F-57).
 */
@Schema(description = "Thông tin thiết bị trong danh sách toàn hệ thống")
public record SystemDeviceResponse(
        @Schema(description = "ID bản ghi đăng ký thiết bị (user_devices.id) — dùng để gỡ máy")
        Long deviceRegId,

        @Schema(description = "ID người dùng sở hữu thiết bị")
        Long userId,

        @Schema(description = "Tên đăng nhập của người dùng", example = "worker_01")
        String username,

        @Schema(description = "Họ và tên của người dùng", example = "Nguyễn Văn A")
        String fullName,

        @Schema(description = "ID đại lý của người dùng (nếu có)")
        Long dealerId,

        @Schema(description = "Tên đại lý của người dùng (nếu có)", example = "Decal Ô Tô Sài Gòn")
        String dealerName,

        @Schema(description = "Tên thiết bị do app gửi lên", example = "PC xưởng")
        String deviceName,

        @Schema(description = "Hệ điều hành / nền tảng", example = "Windows")
        String platform,

        @Schema(description = "Địa chỉ IP lần cuối ghi nhận", example = "113.161.44.2")
        String lastIp,

        @Schema(description = "Thời điểm ghi nhận lần đầu (UTC)")
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime firstSeenAt,

        @Schema(description = "Thời điểm ghi nhận lần cuối (UTC)")
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime lastSeenAt,

        @Schema(description = "Trạng thái cấp phép thiết bị (giữ nguyên tương thích ngược): ACTIVE | REVOKED", example = "ACTIVE")
        String status,

        @Schema(description = "Thời điểm bị gỡ/thu hồi (UTC)")
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime revokedAt,

        @Schema(description = "Người thực hiện gỡ/thu hồi")
        String revokedBy,

        @Schema(description = "Trạng thái cấp phép thiết bị: ACTIVE | REVOKED", example = "ACTIVE")
        String deviceStatus,

        @Schema(description = "Trạng thái phiên đăng nhập: AUTHENTICATED | LOGGED_OUT | EXPIRED | REVOKED | UNKNOWN", example = "AUTHENTICATED")
        String sessionStatus,

        @Schema(description = "Trạng thái hiện diện realtime: ONLINE | OFFLINE | UNKNOWN", example = "ONLINE")
        String presenceStatus,

        @Schema(description = "Thời điểm đăng nhập gần nhất của user (UTC)")
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime lastLoginAt,

        @Schema(description = "Thời điểm đăng xuất gần nhất của thiết bị (UTC)")
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime lastLogoutAt,

        @Schema(description = "Thời điểm bắt đầu phiên Keycloak hiện tại (UTC)")
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime sessionStartedAt,

        @Schema(description = "Thời điểm truy cập gần nhất trên Keycloak (UTC)")
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime sessionLastAccessAt,

        @Schema(description = "Loại client: CUTTING_APP | WEB", example = "CUTTING_APP")
        String clientType,

        @Schema(description = "Phiên bản client")
        String clientVersion,

        @Schema(description = "Thời điểm kiểm tra trạng thái phiên Keycloak (UTC)")
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime sessionCheckedAt,

        @Schema(description = "Có xác minh được phiên qua Keycloak hay không")
        boolean sessionVerified
) {
    public static SystemDeviceResponse from(UserDevice d) {
        return from(d, "UNKNOWN", "UNKNOWN", null, null, null, false);
    }

    public static SystemDeviceResponse from(
            UserDevice d,
            String sessionStatus,
            String presenceStatus,
            LocalDateTime sessionStartedAt,
            LocalDateTime sessionLastAccessAt,
            LocalDateTime sessionCheckedAt,
            boolean sessionVerified
    ) {
        Long dealerId = null;
        String dealerName = null;
        LocalDateTime userLastLoginAt = null;
        if (d.getUser() != null) {
            userLastLoginAt = d.getUser().getLastLoginAt();
            if (d.getUser().getDealer() != null) {
                dealerId = d.getUser().getDealer().getId();
                dealerName = d.getUser().getDealer().getName();
            }
        }
        String devStatus = d.getStatus() != null ? d.getStatus().name() : null;

        return new SystemDeviceResponse(
                d.getId(),
                d.getUser() != null ? d.getUser().getId() : null,
                d.getUser() != null ? d.getUser().getUsername() : null,
                d.getUser() != null ? d.getUser().getFullName() : null,
                dealerId,
                dealerName,
                d.getDeviceName(),
                d.getPlatform(),
                d.getLastIp(),
                d.getFirstSeenAt(),
                d.getLastSeenAt(),
                devStatus,
                d.getRevokedAt(),
                d.getRevokedBy(),
                devStatus,
                sessionStatus,
                presenceStatus,
                userLastLoginAt,
                d.getLastLogoutAt(),
                sessionStartedAt,
                sessionLastAccessAt,
                d.getClientType() != null ? d.getClientType() : "CUTTING_APP",
                d.getClientVersion(),
                sessionCheckedAt,
                sessionVerified
        );
    }
}
