package com.example.svgmanager.dto.internal;

import com.example.svgmanager.util.PasswordUtils;

import com.fasterxml.jackson.annotation.JsonAlias;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Request authentication payload for cutting machine client")
public record InternalLoginRequest(
        @NotBlank(message = "Tên đăng nhập hoặc Gmail là bắt buộc")
        @Schema(description = "Địa chỉ Gmail hoặc Tên đăng nhập", example = "dealer_user01@gmail.com")
        String username,

        @NotBlank(message = "Mật khẩu là bắt buộc")
        @Schema(description = "Mật khẩu", example = "Password123!")
        String password,

        @Schema(description = "Định danh máy — bền qua các lần chạy app. Bắt buộc khi bật giới hạn thiết bị (F-57)", example = "3f9a1c7e02b4d8e6a1f0c2b3d4e5f601")
        @JsonAlias({"deviceName", "device_name", "thietBi", "thiet_bi"})
        String device,

        @Schema(description = "Địa chỉ IP máy client (Địa chỉ IP)", example = "192.168.1.100")
        @JsonAlias({"ip", "ip_address", "diaChiIp", "dia_chi_ip"})
        String ipAddress,
        @Schema(description = "Tên máy để quản trị nhận ra trong danh sách thiết bị (không bắt buộc)", example = "XUONG-01")
        @JsonAlias({"machineName", "machine_name", "tenMay", "ten_may"})
        String deviceLabel,
        @Schema(description = "Hệ điều hành (không bắt buộc)", example = "Windows")
        String platform,

        @Schema(description = "Ghi nhớ đăng nhập trên máy này — true → server xin offline token của Keycloak (F-01). Mặc định false = hành vi cũ", example = "true")
        @JsonAlias({"remember_me", "ghiNho", "ghi_nho"})
        Boolean rememberMe,

        @Schema(description = "Phiên bản phần mềm máy cắt (không bắt buộc)", example = "2.4.1")
        @JsonAlias({"client_version", "appVersion", "app_version"})
        String clientVersion
) {
    public InternalLoginRequest {
        // Thiếu trường (client cũ chưa gửi) = không ghi nhớ — giữ nguyên hành vi cũ
        if (rememberMe == null) {
            rememberMe = Boolean.FALSE;
        }
    }

    public InternalLoginRequest(String username, String password) {
        this(username, password, null, null, null, null, null, null);
    }

    public InternalLoginRequest(String username, String password, String device, String ipAddress) {
        this(username, password, device, ipAddress, null, null, null, null);
    }

    public InternalLoginRequest(String username, String password, String device, String ipAddress,
                                String deviceLabel, String platform) {
        this(username, password, device, ipAddress, deviceLabel, platform, null, null);
    }

    public InternalLoginRequest(String username, String password, String device, String ipAddress,
                                String deviceLabel, String platform, Boolean rememberMe) {
        this(username, password, device, ipAddress, deviceLabel, platform, rememberMe, null);
    }
}
