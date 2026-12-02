package com.example.svgmanager.dto.request;

import com.example.svgmanager.util.PasswordUtils;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Yêu cầu đặt lại mật khẩu mới bằng mã token")
public class ConfirmResetPasswordRequest {

    @NotBlank(message = "Mã token không được để trống")
    @Schema(example = "3a9f1b2c4d5e6f7a8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a", description = "Mã token đặt lại mật khẩu")
    private String token;

    @NotBlank(message = "Mật khẩu mới không được để trống")
    @Size(min = 8, max = 128, message = "Mật khẩu mới phải có độ dài từ 8 đến 128 ký tự")
    @Pattern(
            regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@$!%*?&#^()_+\\-=\\[\\]{};':\"\\\\|,.<>\\/?]).{8,}$",
            message = "Mật khẩu mới phải chứa ít nhất 1 chữ thường, 1 chữ hoa, 1 chữ số và 1 ký tự đặc biệt"
    )
    @Schema(example = "NewSecretPass123!", description = "Mật khẩu mới an toàn")
    private String newPassword;

    @NotBlank(message = "Xác nhận mật khẩu mới không được để trống")
    @Schema(example = "NewSecretPass123!", description = "Nhập lại mật khẩu mới")
    private String confirmPassword;

    public ConfirmResetPasswordRequest() {
    }

    public ConfirmResetPasswordRequest(String token, String newPassword, String confirmPassword) {
        this.token = token;
        this.newPassword = PasswordUtils.trimPassword(newPassword);
        this.confirmPassword = PasswordUtils.trimPassword(confirmPassword);
    }

    public String getToken() {
        return token != null ? token.trim() : null;
    }

    public void setToken(String token) {
        this.token = token != null ? token.trim() : null;
    }

    public String getNewPassword() {
        return PasswordUtils.trimPassword(newPassword);
    }

    public void setNewPassword(String newPassword) {
        this.newPassword = PasswordUtils.trimPassword(newPassword);
    }

    public String getConfirmPassword() {
        return PasswordUtils.trimPassword(confirmPassword);
    }

    public void setConfirmPassword(String confirmPassword) {
        this.confirmPassword = PasswordUtils.trimPassword(confirmPassword);
    }
}
