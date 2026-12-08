package com.example.svgmanager.dto.internal;

import com.fasterxml.jackson.annotation.JsonAlias;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Yêu cầu đăng xuất cho ứng dụng máy cắt")
public record InternalLogoutRequest(
        @Schema(description = "Refresh Token cần thu hồi để hủy phiên làm việc trong Keycloak", example = "eyJhbGciOiJIUzUxMiIsInR5c...")
        String refreshToken,

        @Schema(description = "Thông tin thiết bị (Thiết bị)", example = "Cutter-Roland-GS24")
        @JsonAlias({"deviceName", "device_name", "thietBi", "thiet_bi"})
        String device,

        @Schema(description = "Địa chỉ IP máy client (Địa chỉ IP)", example = "192.168.1.100")
        @JsonAlias({"ip", "ip_address", "diaChiIp", "dia_chi_ip"})
        String ipAddress,

        @Schema(description = "Phiên bản phần mềm máy cắt (không bắt buộc)", example = "2.4.1")
        @JsonAlias({"client_version", "appVersion", "app_version"})
        String clientVersion
) {
    public InternalLogoutRequest(String refreshToken) {
        this(refreshToken, null, null, null);
    }

    public InternalLogoutRequest(String refreshToken, String device, String ipAddress) {
        this(refreshToken, device, ipAddress, null);
    }
}
