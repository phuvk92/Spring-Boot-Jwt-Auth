package com.example.svgmanager.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Kết quả yêu cầu đặt lại mật khẩu")
public class ForgotPasswordResponse {

    @Schema(example = "true", description = "Trạng thái thành công")
    private boolean success;

    @Schema(example = "Nếu địa chỉ email này đã được đăng ký trong hệ thống, chúng tôi sẽ gửi hướng dẫn đặt lại mật khẩu. Vui lòng kiểm tra hộp thư đến và thư rác.", description = "Thông điệp phản hồi chuẩn chống dò quét tài khoản")
    private String message;

    public ForgotPasswordResponse() {
    }

    public ForgotPasswordResponse(boolean success, String message) {
        this.success = success;
        this.message = message;
    }

    public static ForgotPasswordResponse ofGeneric() {
        return new ForgotPasswordResponse(true,
                "Nếu địa chỉ email này đã được đăng ký trong hệ thống, chúng tôi sẽ gửi hướng dẫn đặt lại mật khẩu. Vui lòng kiểm tra hộp thư đến và thư rác.");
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
