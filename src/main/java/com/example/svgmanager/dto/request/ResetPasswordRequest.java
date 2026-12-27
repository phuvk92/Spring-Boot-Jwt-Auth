package com.example.svgmanager.dto.request;

import com.example.svgmanager.util.PasswordUtils;
import com.fasterxml.jackson.annotation.JsonSetter;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Yêu cầu đặt lại mật khẩu người dùng từ Admin")
public class ResetPasswordRequest {

    @NotBlank(message = "Mật khẩu mới không được để trống")
    @Schema(example = "pcut2026", description = "Mật khẩu mới khởi tạo cho tài khoản (kiểm tra theo role tài khoản đích)")
    private String newPassword;

    public ResetPasswordRequest() {
    }

    public ResetPasswordRequest(String newPassword) {
        this.newPassword = PasswordUtils.trimPassword(newPassword);
    }

    public String getNewPassword() {
        return PasswordUtils.trimPassword(newPassword);
    }

    public void setNewPassword(String newPassword) {
        this.newPassword = PasswordUtils.trimPassword(newPassword);
    }
}
