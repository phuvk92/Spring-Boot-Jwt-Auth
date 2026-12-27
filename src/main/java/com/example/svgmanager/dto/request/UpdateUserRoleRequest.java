package com.example.svgmanager.dto.request;

import com.example.svgmanager.entity.Role;
import com.example.svgmanager.util.PasswordUtils;
import com.fasterxml.jackson.annotation.JsonSetter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Request object for updating user role")
public class UpdateUserRoleRequest {

    @NotNull(message = "Role must not be null")
    @Schema(example = "AGENT", description = "New role for the user (ADMIN, AGENT, USER)")
    private Role role;

    @Schema(example = "AdminPass123!", description = "Mật khẩu mới đáp ứng chính sách ADMIN (bắt buộc khi nâng quyền từ USER/AGENT lên ADMIN)")
    private String newPassword;

    public UpdateUserRoleRequest() {
    }

    public UpdateUserRoleRequest(Role role) {
        this.role = role;
    }

    public UpdateUserRoleRequest(Role role, String newPassword) {
        this.role = role;
        this.newPassword = PasswordUtils.trimOptionalPassword(newPassword);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Role role;
        private String newPassword;

        public Builder role(Role role) {
            this.role = role;
            return this;
        }

        public Builder newPassword(String newPassword) {
            this.newPassword = PasswordUtils.trimOptionalPassword(newPassword);
            return this;
        }

        public UpdateUserRoleRequest build() {
            return new UpdateUserRoleRequest(role, newPassword);
        }
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public String getNewPassword() {
        return PasswordUtils.trimOptionalPassword(newPassword);
    }

    @JsonSetter
    public void setNewPassword(String newPassword) {
        this.newPassword = PasswordUtils.trimOptionalPassword(newPassword);
    }
}
