package com.example.svgmanager.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "user_session_events", indexes = {
        @Index(name = "idx_user_session_events_created_at", columnList = "created_at DESC"),
        @Index(name = "idx_user_session_events_user_created", columnList = "user_id, created_at DESC"),
        @Index(name = "idx_user_session_events_dealer_created", columnList = "dealer_id, created_at DESC"),
        @Index(name = "idx_user_session_events_event_type_created", columnList = "event_type, created_at DESC"),
        @Index(name = "idx_user_session_events_client_type_created", columnList = "client_type, created_at DESC")
})
public class UserSessionEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "username", nullable = false, length = 255)
    private String username;

    @Column(name = "role", length = 20)
    private String role;

    @Column(name = "dealer_id")
    private Long dealerId;

    @Column(name = "dealer_name", length = 255)
    private String dealerName;

    @Column(name = "client_type", nullable = false, length = 32)
    private String clientType = "UNKNOWN";

    @Column(name = "client_version", length = 64)
    private String clientVersion;

    @Column(name = "device_id", length = 128)
    private String deviceId;

    @Column(name = "device_reg_id")
    private Long deviceRegId;

    @Column(name = "device_name", length = 255)
    private String deviceName;

    @Column(name = "session_id", length = 64)
    private String sessionId;

    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;

    @Column(name = "result", nullable = false, length = 20)
    private String result;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    @Column(name = "details", columnDefinition = "TEXT")
    private String details;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public UserSessionEvent() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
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

    public String getClientType() {
        return clientType;
    }

    public void setClientType(String clientType) {
        this.clientType = clientType;
    }

    public String getClientVersion() {
        return clientVersion;
    }

    public void setClientVersion(String clientVersion) {
        this.clientVersion = clientVersion;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public void setDeviceId(String deviceId) {
        this.deviceId = deviceId;
    }

    public Long getDeviceRegId() {
        return deviceRegId;
    }

    public void setDeviceRegId(Long deviceRegId) {
        this.deviceRegId = deviceRegId;
    }

    public String getDeviceName() {
        return deviceName;
    }

    public void setDeviceName(String deviceName) {
        this.deviceName = deviceName;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public void setErrorCode(String errorCode) {
        this.errorCode = errorCode;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }

    public String getDetails() {
        return details;
    }

    public void setDetails(String details) {
        this.details = details;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
