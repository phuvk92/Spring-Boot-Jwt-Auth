package com.example.svgmanager.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Response cập nhật trực tiếp trạng thái tài khoản hỗ trợ")
public class AccountSupportResponse {

    @Schema(description = "ID tài khoản người dùng", example = "123")
    private Long id;

    @Schema(description = "Trạng thái tài khoản hỗ trợ sau cập nhật", example = "true")
    private boolean accountSupport;

    public AccountSupportResponse() {
    }

    public AccountSupportResponse(Long id, boolean accountSupport) {
        this.id = id;
        this.accountSupport = accountSupport;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public boolean isAccountSupport() {
        return accountSupport;
    }

    public void setAccountSupport(boolean accountSupport) {
        this.accountSupport = accountSupport;
    }
}
