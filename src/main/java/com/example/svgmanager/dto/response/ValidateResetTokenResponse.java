package com.example.svgmanager.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Kết quả kiểm tra tính hợp lệ của mã đặt lại mật khẩu")
public class ValidateResetTokenResponse {

    @Schema(example = "true", description = "Mã token hợp lệ hay không")
    private boolean valid;

    @Schema(example = "Token hợp lệ", description = "Thông báo kết quả kiểm tra")
    private String message;

    @Schema(example = "a***n@example.com", description = "Email đã được che mờ để hiển thị gợi nhớ an toàn", nullable = true)
    private String maskedEmail;

    public ValidateResetTokenResponse() {
    }

    public ValidateResetTokenResponse(boolean valid, String message, String maskedEmail) {
        this.valid = valid;
        this.message = message;
        this.maskedEmail = maskedEmail;
    }

    public static ValidateResetTokenResponse valid(String maskedEmail) {
        return new ValidateResetTokenResponse(true, "Mã token hợp lệ", maskedEmail);
    }

    public static ValidateResetTokenResponse invalid(String message) {
        return new ValidateResetTokenResponse(false, message, null);
    }

    public boolean isValid() {
        return valid;
    }

    public void setValid(boolean valid) {
        this.valid = valid;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getMaskedEmail() {
        return maskedEmail;
    }

    public void setMaskedEmail(String maskedEmail) {
        this.maskedEmail = maskedEmail;
    }
}
