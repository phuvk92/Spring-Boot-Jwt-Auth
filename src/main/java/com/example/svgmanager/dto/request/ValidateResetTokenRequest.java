package com.example.svgmanager.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Yêu cầu kiểm tra tính hợp lệ của mã đặt lại mật khẩu")
public class ValidateResetTokenRequest {

    @NotBlank(message = "Mã token không được để trống")
    @Size(min = 16, max = 256, message = "Độ dài mã token không hợp lệ")
    @Schema(example = "3a9f1b2c4d5e6f7a8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a", description = "Mã token đặt lại mật khẩu nhận được từ email")
    private String token;

    public ValidateResetTokenRequest() {
    }

    public ValidateResetTokenRequest(String token) {
        this.token = token;
    }

    public String getToken() {
        return token != null ? token.trim() : null;
    }

    public void setToken(String token) {
        this.token = token != null ? token.trim() : null;
    }
}
