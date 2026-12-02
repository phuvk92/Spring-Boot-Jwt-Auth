package com.example.svgmanager.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Kết quả đặt lại mật khẩu thành công")
public class ResetPasswordResponse {

    @Schema(example = "true", description = "Trạng thái đặt lại mật khẩu")
    private boolean success;

    @Schema(example = "Đặt lại mật khẩu thành công. Vui lòng đăng nhập bằng mật khẩu mới.", description = "Thông báo kết quả")
    private String message;

    public ResetPasswordResponse() {
    }

    public ResetPasswordResponse(boolean success, String message) {
        this.success = success;
        this.message = message;
    }

    public static ResetPasswordResponse ok() {
        return new ResetPasswordResponse(true, "Đặt lại mật khẩu thành công. Vui lòng đăng nhập bằng mật khẩu mới.");
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
