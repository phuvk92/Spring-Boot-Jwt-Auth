package com.example.svgmanager.dto.response;

import com.example.svgmanager.entity.Role;
import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "User details response")
public class UserResponse {

    @Schema(description = "Unique user ID", example = "1")
    private Long id;

    @Schema(description = "Keycloak User ID", example = "4c529cf1-0c58-45e3-9366-07ceb2cb1ec5")
    private String keycloakUserId;

    @Schema(description = "Username", example = "john_doe")
    private String username;

    @Schema(description = "Email address", example = "john@example.com")
    private String email;

    @Schema(description = "Full name of the user", example = "John Doe")
    private String fullName;

    @Schema(description = "Contact phone number", example = "+84901234567")
    private String phone;

    @Schema(description = "Assigned user role", example = "USER")
    private Role role;

    @Schema(description = "ID of the managing Agent if role is USER", example = "2")
    private Long agentId;

    @Schema(description = "Username of the managing Agent if role is USER", example = "agent_smith")
    private String agentUsername;

    @Schema(description = "ID của đại lý / chi nhánh trực thuộc", example = "1")
    private Long dealerId;

    @Schema(description = "Tên đại lý / chi nhánh", example = "Decal Ô Tô Sài Gòn")
    private String dealerName;

    @Schema(description = "Mã đại lý", example = "DL-0104")
    private String dealerCode;

    @Schema(description = "Account enabled status", example = "true")
    private boolean enabled;

    @Schema(description = "Đánh dấu tài khoản hỗ trợ do ADMIN thiết lập (luôn false với ADMIN)", example = "false", requiredMode = Schema.RequiredMode.REQUIRED)
    private boolean accountSupport;

    @Schema(description = "Account creation timestamp", example = "2026-03-30T10:00:00")
    private LocalDateTime createdAt;

    @Schema(description = "Account last update timestamp", example = "2026-03-30T10:00:00")
    private LocalDateTime updatedAt;

    @Schema(description = "User avatar URL or base64 data")
    private String avatar;

    @Schema(description = "Last login timestamp (UTC)", example = "2026-03-30T10:00:00Z")
    @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
    private LocalDateTime lastLoginAt;

    @Schema(description = "Last logout timestamp (UTC)", example = "2026-03-30T12:00:00Z")
    @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
    private LocalDateTime lastLogoutAt;

    @Schema(description = "Last seen / heartbeat timestamp (UTC)", example = "2026-03-30T10:05:00Z")
    @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
    private LocalDateTime lastSeenAt;

    @Schema(description = "Realtime session status: AUTHENTICATED | LOGGED_OUT | EXPIRED | REVOKED | UNKNOWN")
    private String sessionStatus;

    @Schema(description = "Realtime online presence status: ONLINE | OFFLINE | UNKNOWN")
    private String presenceStatus;

    @Schema(description = "Number of active Keycloak sessions")
    private Integer activeSessionCount;

    @Schema(description = "Active Keycloak session started timestamp (UTC)")
    @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
    private LocalDateTime sessionStartedAt;

    @Schema(description = "Active Keycloak session last access timestamp (UTC)")
    @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
    private LocalDateTime sessionLastAccessAt;

    @Schema(description = "Client types currently holding active sessions (e.g. WEB, CUTTING_APP)")
    private List<String> clientTypes;

    @Schema(description = "Timestamp when session status was checked against Keycloak (UTC)")
    @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
    private LocalDateTime sessionCheckedAt;

    @Schema(description = "Whether Keycloak session verification succeeded")
    private Boolean sessionVerified;

    @Schema(description = "Ngày hết hạn tài khoản (yyyy-MM-dd). null = không hết hạn. Riêng ADMIN không áp dụng điều kiện hết hạn.", example = "2026-12-31")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate expirationDate;

    @Schema(description = "Tài khoản đã hết hạn hay chưa", example = "false")
    private boolean expired;

    @Schema(description = "Số ngày được phân bổ từ quỹ đại lý", example = "360")
    private Integer allocatedDays;

    @Schema(description = "Danh sách ID danh mục kho mẫu & part được cấp quyền", example = "[1, 2]")
    private List<Long> partCategoryIds;

    public UserResponse() {
    }

    public UserResponse(Long id, String keycloakUserId, String username, String email, String fullName, String phone,
                        Role role, Long agentId, String agentUsername, Long dealerId, String dealerName, String dealerCode,
                        boolean enabled, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.keycloakUserId = keycloakUserId;
        this.username = username;
        this.email = email;
        this.fullName = fullName;
        this.phone = phone;
        this.role = role;
        this.agentId = agentId;
        this.agentUsername = agentUsername;
        this.dealerId = dealerId;
        this.dealerName = dealerName;
        this.dealerCode = dealerCode;
        this.enabled = enabled;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long id;
        private String keycloakUserId;
        private String username;
        private String email;
        private String fullName;
        private String phone;
        private Role role;
        private Long agentId;
        private String agentUsername;
        private Long dealerId;
        private String dealerName;
        private String dealerCode;
        private boolean enabled;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        private LocalDate expirationDate;
        private Integer allocatedDays;
        private boolean expired;
        private List<Long> partCategoryIds;
        private boolean accountSupport;

        public Builder id(Long id) {
            this.id = id;
            return this;
        }

        public Builder keycloakUserId(String keycloakUserId) {
            this.keycloakUserId = keycloakUserId;
            return this;
        }

        public Builder username(String username) {
            this.username = username;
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

        public Builder agentUsername(String agentUsername) {
            this.agentUsername = agentUsername;
            return this;
        }

        public Builder dealerId(Long dealerId) {
            this.dealerId = dealerId;
            return this;
        }

        public Builder dealerName(String dealerName) {
            this.dealerName = dealerName;
            return this;
        }

        public Builder dealerCode(String dealerCode) {
            this.dealerCode = dealerCode;
            return this;
        }

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public Builder createdAt(LocalDateTime createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Builder updatedAt(LocalDateTime updatedAt) {
            this.updatedAt = updatedAt;
            return this;
        }

        public Builder expirationDate(LocalDate expirationDate) {
            this.expirationDate = expirationDate;
            return this;
        }

        public Builder allocatedDays(Integer allocatedDays) {
            this.allocatedDays = allocatedDays;
            return this;
        }

        public Builder expired(boolean expired) {
            this.expired = expired;
            return this;
        }

        public Builder partCategoryIds(List<Long> partCategoryIds) {
            this.partCategoryIds = partCategoryIds;
            return this;
        }

        public Builder accountSupport(boolean accountSupport) {
            this.accountSupport = accountSupport;
            return this;
        }

        public UserResponse build() {
            UserResponse res = new UserResponse(id, keycloakUserId, username, email, fullName, phone, role, agentId, agentUsername,
                    dealerId, dealerName, dealerCode, enabled, createdAt, updatedAt);
            res.setExpirationDate(this.expirationDate);
            res.setAllocatedDays(this.allocatedDays);
            res.setExpired(this.expired);
            res.setPartCategoryIds(this.partCategoryIds);
            res.setAccountSupport(this.accountSupport);
            return res;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getKeycloakUserId() {
        return keycloakUserId;
    }

    public void setKeycloakUserId(String keycloakUserId) {
        this.keycloakUserId = keycloakUserId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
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

    public String getAgentUsername() {
        return agentUsername;
    }

    public void setAgentUsername(String agentUsername) {
        this.agentUsername = agentUsername;
    }

    public Long getDealerId() {
        return dealerId;
    }

    public void setDealerId(Long dealerId) {
        this.dealerId = dealerId;
    }

    public String getDealerName() {
        return dealerName;
    }

    public void setDealerName(String dealerName) {
        this.dealerName = dealerName;
    }

    public String getDealerCode() {
        return dealerCode;
    }

    public void setDealerCode(String dealerCode) {
        this.dealerCode = dealerCode;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isAccountSupport() {
        return accountSupport;
    }

    public void setAccountSupport(boolean accountSupport) {
        this.accountSupport = accountSupport;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    @Schema(description = "Số máy tối đa riêng của tài khoản (F-57) — null = dùng mặc định hệ thống")
    private Integer maxDevices;

    @Schema(description = "Số máy tối đa đang áp dụng (đã tính mặc định)", example = "1")
    private int effectiveMaxDevices;

    @Schema(description = "Số thiết bị ACTIVE hiện tại của tài khoản", example = "1")
    private Integer activeDeviceCount;

    @Schema(description = "Đơn vị đo mặc định của người dùng (mm, cm, inch)", example = "mm")
    private String defaultUnit;

    public Integer getMaxDevices() {
        return maxDevices;
    }

    public void setMaxDevices(Integer maxDevices) {
        this.maxDevices = maxDevices;
    }

    public int getEffectiveMaxDevices() {
        return effectiveMaxDevices;
    }

    public void setEffectiveMaxDevices(int effectiveMaxDevices) {
        this.effectiveMaxDevices = effectiveMaxDevices;
    }

    public Integer getActiveDeviceCount() {
        return activeDeviceCount;
    }

    public void setActiveDeviceCount(Integer activeDeviceCount) {
        this.activeDeviceCount = activeDeviceCount;
    }

    public String getDefaultUnit() {
        return defaultUnit;
    }

    public void setDefaultUnit(String defaultUnit) {
        this.defaultUnit = defaultUnit;
    }

    public LocalDate getExpirationDate() {
        return expirationDate;
    }

    public void setExpirationDate(LocalDate expirationDate) {
        this.expirationDate = expirationDate;
    }

    public Integer getAllocatedDays() {
        return allocatedDays != null ? allocatedDays : 0;
    }

    public void setAllocatedDays(Integer allocatedDays) {
        this.allocatedDays = allocatedDays != null ? allocatedDays : 0;
    }

    public boolean isExpired() {
        return expired;
    }

    public void setExpired(boolean expired) {
        this.expired = expired;
    }

    public List<Long> getPartCategoryIds() {
        return partCategoryIds;
    }

    public void setPartCategoryIds(List<Long> partCategoryIds) {
        this.partCategoryIds = partCategoryIds;
    }

    public String getAvatar() {
        return avatar;
    }

    public void setAvatar(String avatar) {
        this.avatar = avatar;
    }

    public LocalDateTime getLastLoginAt() {
        return lastLoginAt;
    }

    public void setLastLoginAt(LocalDateTime lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }

    public LocalDateTime getLastLogoutAt() {
        return lastLogoutAt;
    }

    public void setLastLogoutAt(LocalDateTime lastLogoutAt) {
        this.lastLogoutAt = lastLogoutAt;
    }

    public LocalDateTime getLastSeenAt() {
        return lastSeenAt;
    }

    public void setLastSeenAt(LocalDateTime lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }

    public String getSessionStatus() {
        return sessionStatus;
    }

    public void setSessionStatus(String sessionStatus) {
        this.sessionStatus = sessionStatus;
    }

    public String getPresenceStatus() {
        return presenceStatus;
    }

    public void setPresenceStatus(String presenceStatus) {
        this.presenceStatus = presenceStatus;
    }

    public Integer getActiveSessionCount() {
        return activeSessionCount;
    }

    public void setActiveSessionCount(Integer activeSessionCount) {
        this.activeSessionCount = activeSessionCount;
    }

    public LocalDateTime getSessionStartedAt() {
        return sessionStartedAt;
    }

    public void setSessionStartedAt(LocalDateTime sessionStartedAt) {
        this.sessionStartedAt = sessionStartedAt;
    }

    public LocalDateTime getSessionLastAccessAt() {
        return sessionLastAccessAt;
    }

    public void setSessionLastAccessAt(LocalDateTime sessionLastAccessAt) {
        this.sessionLastAccessAt = sessionLastAccessAt;
    }

    public List<String> getClientTypes() {
        return clientTypes;
    }

    public void setClientTypes(List<String> clientTypes) {
        this.clientTypes = clientTypes;
    }

    public LocalDateTime getSessionCheckedAt() {
        return sessionCheckedAt;
    }

    public void setSessionCheckedAt(LocalDateTime sessionCheckedAt) {
        this.sessionCheckedAt = sessionCheckedAt;
    }

    public Boolean getSessionVerified() {
        return sessionVerified;
    }

    public void setSessionVerified(Boolean sessionVerified) {
        this.sessionVerified = sessionVerified;
    }
}
