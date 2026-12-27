package com.example.svgmanager.dto.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDate;
import java.util.List;

import com.example.svgmanager.entity.Role;
import com.example.svgmanager.util.PasswordUtils;
import com.example.svgmanager.util.StrictBooleanDeserializer;
import com.example.svgmanager.util.UsernameUtils;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Request object for updating an existing user")
public class UpdateUserRequest {

    @Size(min = 3, max = 50, message = "Tên đăng nhập phải từ 3 đến 50 ký tự")
    @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Chỉ được sử dụng chữ cái tiếng Anh, số, dấu gạch dưới (_) và dấu gạch ngang (-)")
    @Schema(example = "updated_user", description = "Tên đăng nhập mới (tùy chọn, để trống nếu giữ nguyên)")
    private String username;

    @NotBlank(message = "Email cannot be blank")
    @Email(message = "Email must be a valid email address")
    @Size(max = 255, message = "Email cannot exceed 255 characters")
    @Schema(example = "updated_user@example.com", description = "User email address")
    private String email;

    @Schema(example = "Nguyen Van A", description = "Full name of the user")
    @Size(max = 255, message = "Full name cannot exceed 255 characters")
    private String fullName;

    @Schema(example = "+84901234567", description = "Contact phone number")
    @Size(max = 50, message = "Phone number cannot exceed 50 characters")
    private String phone;

    @Schema(example = "USER", description = "User role (optional, ADMIN only for promotion)")
    private Role role;

    @Deprecated
    @Schema(example = "2", description = "Không dùng nữa — Đại lý được quản lý qua dealerId", deprecated = true)
    private Long agentId;

    @Schema(example = "1", description = "ID của đại lý / chi nhánh trực thuộc")
    private Long dealerId;

    @Schema(example = "true", description = "Account active status")
    private Boolean enabled = true;

    @Schema(example = "pcut2026", description = "Optional new password (validated according to target role policy). Leave null or empty to keep current password.")
    private String password;

    @Schema(example = "360", description = "Số ngày phân bổ mới từ quỹ đại lý nếu muốn thay đổi")
    private Integer allocatedDays;

    @Schema(example = "2026-12-31", description = "Ngày hết hạn tài khoản (yyyy-MM-dd). Tùy chọn. Truyền null để chuyển thành Không hết hạn.")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate expirationDate;

    @Schema(description = "Số máy tối đa (F-57) — chỉ ADMIN. 0 = về mặc định hệ thống. Bỏ trống = giữ nguyên", example = "1")
    @jakarta.validation.constraints.Min(0)
    @jakarta.validation.constraints.Max(50)
    private Integer maxDevices;

    @Schema(description = "Danh sách ID danh mục kho mẫu & part được cấp quyền. null = giữ nguyên, rỗng [] = thu hồi toàn bộ", example = "[1, 2]")
    private List<Long> partCategoryIds;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonDeserialize(using = StrictBooleanDeserializer.class)
    @Schema(description = "Đánh dấu tài khoản hỗ trợ (không truyền = giữ nguyên; true = bật; false = tắt; null = không hợp lệ; ADMIN luôn false)", example = "true")
    private Boolean accountSupport;

    @JsonIgnore
    private boolean accountSupportExplicitlyNull = false;

    public UpdateUserRequest() {
    }

    public UpdateUserRequest(String email, String fullName, String phone, Role role, Long agentId, Long dealerId, Boolean enabled, String password) {
        this(null, email, fullName, phone, role, agentId, dealerId, enabled, password);
    }

    public UpdateUserRequest(String username, String email, String fullName, String phone, Role role, Long agentId, Long dealerId, Boolean enabled, String password) {
        this.username = UsernameUtils.trimUsername(username);
        this.email = email;
        this.fullName = fullName;
        this.phone = phone;
        this.role = role;
        this.agentId = agentId;
        this.dealerId = dealerId;
        this.enabled = enabled != null ? enabled : true;
        setPassword(password);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String username;
        private String email;
        private String fullName;
        private String phone;
        private Role role;
        private Long agentId;
        private Long dealerId;
        private Boolean enabled = true;
        private String password;
        private Integer allocatedDays;
        private LocalDate expirationDate;
        private Integer maxDevices;
        private List<Long> partCategoryIds;
        private Boolean accountSupport;

        public Builder username(String username) {
            this.username = UsernameUtils.trimUsername(username);
            return this;
        }

        public Builder email(String email) {
            this.email = email;
            return this;
        }

        public Builder fullName(String fullName) {
            this.fullName = fullName;
            return this;
        }

        public Builder phone(String phone) {
            this.phone = phone;
            return this;
        }

        public Builder role(Role role) {
            this.role = role;
            return this;
        }

        public Builder agentId(Long agentId) {
            this.agentId = agentId;
            return this;
        }

        public Builder dealerId(Long dealerId) {
            this.dealerId = dealerId;
            return this;
        }

        public Builder enabled(Boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public Builder password(String password) {
            this.password = password;
            return this;
        }

        public Builder allocatedDays(Integer allocatedDays) {
            this.allocatedDays = allocatedDays;
            return this;
        }

        public Builder expirationDate(LocalDate expirationDate) {
            this.expirationDate = expirationDate;
            return this;
        }

        public Builder maxDevices(Integer maxDevices) {
            this.maxDevices = maxDevices;
            return this;
        }

        public Builder partCategoryIds(List<Long> partCategoryIds) {
            this.partCategoryIds = partCategoryIds;
            return this;
        }

        public Builder accountSupport(Boolean accountSupport) {
            this.accountSupport = accountSupport;
            return this;
        }

        public UpdateUserRequest build() {
            UpdateUserRequest req = new UpdateUserRequest(username, email, fullName, phone, role, agentId, dealerId, enabled, password);
            req.setAllocatedDays(this.allocatedDays);
            req.setExpirationDate(this.expirationDate);
            req.setMaxDevices(this.maxDevices);
            req.setPartCategoryIds(this.partCategoryIds);
            req.accountSupport = this.accountSupport;
            return req;
        }
    }

    public String getUsername() {
        return UsernameUtils.trimUsername(username);
    }

    @JsonSetter
    public void setUsername(String username) {
        this.username = UsernameUtils.trimUsername(username);
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public Long getAgentId() {
        return agentId;
    }

    public void setAgentId(Long agentId) {
        this.agentId = agentId;
    }

    public Long getDealerId() {
        return dealerId;
    }

    public void setDealerId(Long dealerId) {
        this.dealerId = dealerId;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }

    public String getPassword() {
        return PasswordUtils.trimOptionalPassword(password);
    }

    @JsonSetter
    public void setPassword(String password) {
        this.password = PasswordUtils.trimOptionalPassword(password);
    }

    public Integer getMaxDevices() {
        return maxDevices;
    }

    public void setMaxDevices(Integer maxDevices) {
        this.maxDevices = maxDevices;
    }

    public Integer getAllocatedDays() {
        return allocatedDays;
    }

    public void setAllocatedDays(Integer allocatedDays) {
        this.allocatedDays = allocatedDays;
    }

    public LocalDate getExpirationDate() {
        return expirationDate;
    }

    public void setExpirationDate(LocalDate expirationDate) {
        this.expirationDate = expirationDate;
    }

    public List<Long> getPartCategoryIds() {
        return partCategoryIds;
    }

    public void setPartCategoryIds(List<Long> partCategoryIds) {
        this.partCategoryIds = partCategoryIds;
    }

    public Boolean getAccountSupport() {
        return accountSupport;
    }

    @JsonSetter("accountSupport")
    public void setAccountSupport(Boolean accountSupport) {
        this.accountSupport = accountSupport;
        this.accountSupportExplicitlyNull = (accountSupport == null);
    }

    public boolean isAccountSupportExplicitlyNull() {
        return accountSupportExplicitlyNull;
    }
}
