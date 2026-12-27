package com.example.svgmanager.dto.request;

import com.example.svgmanager.util.StrictBooleanDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Request cập nhật trực tiếp trạng thái tài khoản hỗ trợ (ADMIN only)")
public class UpdateAccountSupportRequest {

    @NotNull(message = "Giá trị accountSupport không được để trống (null)")
    @JsonDeserialize(using = StrictBooleanDeserializer.class)
    @Schema(
            description = "Đánh dấu tài khoản hỗ trợ (chỉ chấp nhận boolean true hoặc false)",
            example = "true",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private Boolean accountSupport;

    public UpdateAccountSupportRequest() {
    }

    public UpdateAccountSupportRequest(Boolean accountSupport) {
        this.accountSupport = accountSupport;
    }

    public Boolean getAccountSupport() {
        return accountSupport;
    }

    public void setAccountSupport(Boolean accountSupport) {
        this.accountSupport = accountSupport;
    }
}
