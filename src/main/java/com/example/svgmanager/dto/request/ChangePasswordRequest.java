package com.example.svgmanager.dto.request;

import com.example.svgmanager.util.PasswordUtils;
import com.fasterxml.jackson.annotation.JsonSetter;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Request object for changing user password")
public class ChangePasswordRequest {

    @NotBlank(message = "Current password cannot be blank")
    @Schema(example = "Password123!", description = "Current active password")
    private String currentPassword;

    @NotBlank(message = "New password cannot be blank")
    @Schema(example = "NewPassword123!", description = "New password complying with role-based security rules")
    private String newPassword;

    @Schema(example = "NewPassword123!", description = "Optional confirmation of new password")
    private String confirmPassword;

    public ChangePasswordRequest() {
    }

    public ChangePasswordRequest(String currentPassword, String newPassword, String confirmPassword) {
        this.currentPassword = PasswordUtils.trimPassword(currentPassword);
        this.newPassword = PasswordUtils.trimPassword(newPassword);
        this.confirmPassword = PasswordUtils.trimPassword(confirmPassword);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String currentPassword;
        private String newPassword;
        private String confirmPassword;

        public Builder currentPassword(String currentPassword) {
            this.currentPassword = PasswordUtils.trimPassword(currentPassword);
            return this;
        }

        public Builder newPassword(String newPassword) {
            this.newPassword = PasswordUtils.trimPassword(newPassword);
            return this;
        }

        public Builder confirmPassword(String confirmPassword) {
            this.confirmPassword = PasswordUtils.trimPassword(confirmPassword);
            return this;
        }

        public ChangePasswordRequest build() {
            return new ChangePasswordRequest(currentPassword, newPassword, confirmPassword);
        }
    }

    public String getCurrentPassword() {
        return PasswordUtils.trimPassword(currentPassword);
    }

    public void setCurrentPassword(String currentPassword) {
        this.currentPassword = PasswordUtils.trimPassword(currentPassword);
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
