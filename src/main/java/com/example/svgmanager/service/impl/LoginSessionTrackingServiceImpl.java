package com.example.svgmanager.service.impl;

import com.example.svgmanager.entity.User;
import com.example.svgmanager.entity.UserDevice;
import com.example.svgmanager.entity.UserSessionEvent;
import com.example.svgmanager.repository.UserDeviceRepository;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.repository.UserSessionEventRepository;
import com.example.svgmanager.service.LoginSessionTrackingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class LoginSessionTrackingServiceImpl implements LoginSessionTrackingService {

    private static final Logger log = LoggerFactory.getLogger(LoginSessionTrackingServiceImpl.class);

    private final UserRepository userRepository;
    private final UserDeviceRepository userDeviceRepository;
    private final UserSessionEventRepository userSessionEventRepository;
    private final long heartbeatRateLimitMillis;

    private final Map<Long, Long> userHeartbeatLastWriteMs = new ConcurrentHashMap<>();
    private final Map<Long, Long> deviceHeartbeatLastWriteMs = new ConcurrentHashMap<>();

    @Autowired
    public LoginSessionTrackingServiceImpl(
            UserRepository userRepository,
            UserDeviceRepository userDeviceRepository,
            UserSessionEventRepository userSessionEventRepository,
            @Value("${app.presence.heartbeat-rate-limit-seconds:15}") long heartbeatRateLimitSeconds
    ) {
        this.userRepository = userRepository;
        this.userDeviceRepository = userDeviceRepository;
        this.userSessionEventRepository = userSessionEventRepository;
        this.heartbeatRateLimitMillis = Math.max(0L, heartbeatRateLimitSeconds) * 1000L;
    }

    @Override
    @Transactional
    public void recordLoginSuccess(
            User user,
            String clientType,
            String clientVersion,
            String deviceId,
            Long deviceRegId,
            String deviceName,
            String sessionId,
            String ipAddress,
            String details
    ) {
        if (user == null || user.getId() == null) {
            return;
        }
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);

        userRepository.updateLastLoginAtIfNewer(user.getId(), nowUtc);
        userRepository.updateLastSeenAtIfNewer(user.getId(), nowUtc);

        if (user.getLastLoginAt() == null || user.getLastLoginAt().isBefore(nowUtc)) {
            user.setLastLoginAt(nowUtc);
        }
        if (user.getLastSeenAt() == null || user.getLastSeenAt().isBefore(nowUtc)) {
            user.setLastSeenAt(nowUtc);
        }

        UserSessionEvent event = baseEvent(user, user.getUsername(), user.getRole() != null ? user.getRole().name() : null,
                clientType, clientVersion, deviceId, deviceRegId, deviceName, sessionId, ipAddress);
        event.setEventType("LOGIN_SUCCESS");
        event.setResult("SUCCESS");
        event.setDetails(details);
        event.setCreatedAt(nowUtc);
        userSessionEventRepository.save(event);
    }

    @Override
    @Transactional
    public void recordLoginFailure(
            User user,
            String usernameAttempted,
            String clientType,
            String clientVersion,
            String deviceId,
            String ipAddress,
            String eventType,
            String errorCode,
            String details
    ) {
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        String effectiveUsername = user != null ? user.getUsername()
                : (StringUtils.hasText(usernameAttempted) ? usernameAttempted.trim() : "unknown");
        String effectiveRole = (user != null && user.getRole() != null) ? user.getRole().name() : null;

        UserSessionEvent event = baseEvent(user, effectiveUsername, effectiveRole,
                clientType, clientVersion, deviceId, null, null, null, ipAddress);
        event.setEventType(StringUtils.hasText(eventType) ? eventType : "LOGIN_FAILED");
        event.setResult("FAILED");
        event.setErrorCode(errorCode);
        event.setDetails(details);
        event.setCreatedAt(nowUtc);
        userSessionEventRepository.save(event);
    }

    @Override
    @Transactional
    public void recordLogout(
            User user,
            String username,
            String role,
            String clientType,
            String clientVersion,
            String deviceId,
            Long deviceRegId,
            String deviceName,
            String sessionId,
            String ipAddress,
            String details
    ) {
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        if (user != null && user.getId() != null) {
            userRepository.updateLastLogoutAtIfNewer(user.getId(), nowUtc);
            if (user.getLastLogoutAt() == null || user.getLastLogoutAt().isBefore(nowUtc)) {
                user.setLastLogoutAt(nowUtc);
            }
        }

        String effectiveUsername = (user != null && StringUtils.hasText(user.getUsername()))
                ? user.getUsername()
                : (StringUtils.hasText(username) ? username.trim() : "anonymous");
        String effectiveRole = (user != null && user.getRole() != null) ? user.getRole().name() : role;

        UserSessionEvent event = baseEvent(user, effectiveUsername, effectiveRole,
                clientType, clientVersion, deviceId, deviceRegId, deviceName, sessionId, ipAddress);
        event.setEventType("LOGOUT");
        event.setResult("SUCCESS");
        event.setDetails(details);
        event.setCreatedAt(nowUtc);
        userSessionEventRepository.save(event);
    }

    @Override
    @Transactional
    public void recordDeviceEvent(
            User user,
            UserDevice device,
            String eventType,
            String result,
            String errorCode,
            String ipAddress,
            String details
    ) {
        if (user == null) {
            return;
        }
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        UserSessionEvent event = baseEvent(
                user,
                user.getUsername(),
                user.getRole() != null ? user.getRole().name() : null,
                device != null && StringUtils.hasText(device.getClientType()) ? device.getClientType() : "CUTTING_APP",
                device != null ? device.getClientVersion() : null,
                device != null ? device.getDeviceId() : null,
                device != null ? device.getId() : null,
                device != null ? device.getDeviceName() : null,
                device != null ? (device.getKeycloakSessionId() != null ? device.getKeycloakSessionId() : device.getLastKeycloakSessionId()) : null,
                StringUtils.hasText(ipAddress) ? ipAddress : (device != null ? device.getLastIp() : null)
        );
        event.setEventType(eventType);
        event.setResult(StringUtils.hasText(result) ? result : "SUCCESS");
        event.setErrorCode(errorCode);
        event.setDetails(details);
        event.setCreatedAt(nowUtc);
        userSessionEventRepository.save(event);
    }

    @Override
    @Transactional
    public boolean touchUserHeartbeat(User user, String clientType, String ipAddress) {
        if (user == null || user.getId() == null) {
            return false;
        }
        if (isThrottled(userHeartbeatLastWriteMs, user.getId())) {
            return true;
        }
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        userRepository.updateLastSeenAtIfNewer(user.getId(), nowUtc);
        if (user.getLastSeenAt() == null || user.getLastSeenAt().isBefore(nowUtc)) {
            user.setLastSeenAt(nowUtc);
        }
        log.debug("[HEARTBEAT_USER] user='{}' clientType='{}' ip='{}'", user.getUsername(), clientType, ipAddress);
        return false;
    }

    @Override
    @Transactional
    public boolean touchDeviceHeartbeat(User user, UserDevice device, String clientVersion, String ipAddress) {
        if (user == null || user.getId() == null) {
            return false;
        }
        boolean userThrottled = isThrottled(userHeartbeatLastWriteMs, user.getId());
        boolean deviceThrottled = device != null && device.getId() != null
                && isThrottled(deviceHeartbeatLastWriteMs, device.getId());

        if (userThrottled && (device == null || deviceThrottled)) {
            return true;
        }

        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        if (!userThrottled) {
            userRepository.updateLastSeenAtIfNewer(user.getId(), nowUtc);
            if (user.getLastSeenAt() == null || user.getLastSeenAt().isBefore(nowUtc)) {
                user.setLastSeenAt(nowUtc);
            }
        }
        if (device != null && !deviceThrottled) {
            if (device.getLastSeenAt() == null || device.getLastSeenAt().isBefore(nowUtc)) {
                device.setLastSeenAt(nowUtc);
            }
            device.setLastSessionStatus("AUTHENTICATED");
            if (!StringUtils.hasText(device.getClientType())) {
                device.setClientType("CUTTING_APP");
            }
            if (StringUtils.hasText(clientVersion)) {
                device.setClientVersion(clientVersion.trim());
            }
            if (StringUtils.hasText(ipAddress)) {
                device.setLastIp(ipAddress.trim());
            }
            userDeviceRepository.save(device);
        }
        log.debug("[HEARTBEAT_DEVICE] user='{}' deviceId='{}'",
                user.getUsername(), device != null ? device.getDeviceId() : null);
        return false;
    }

    private boolean isThrottled(Map<Long, Long> map, Long key) {
        if (heartbeatRateLimitMillis <= 0L) {
            return false;
        }
        long nowMs = System.currentTimeMillis();
        AtomicBoolean throttled = new AtomicBoolean(false);
        map.compute(key, (k, lastWriteMs) -> {
            if (lastWriteMs != null && (nowMs - lastWriteMs) < heartbeatRateLimitMillis) {
                throttled.set(true);
                return lastWriteMs;
            }
            return nowMs;
        });
        return throttled.get();
    }

    private static UserSessionEvent baseEvent(
            User user,
            String username,
            String role,
            String clientType,
            String clientVersion,
            String deviceId,
            Long deviceRegId,
            String deviceName,
            String sessionId,
            String ipAddress
    ) {
        UserSessionEvent event = new UserSessionEvent();
        if (user != null) {
            event.setUserId(user.getId());
            if (user.getDealer() != null) {
                event.setDealerId(user.getDealer().getId());
                event.setDealerName(user.getDealer().getName());
            }
        }
        event.setUsername(StringUtils.hasText(username) ? username.trim() : "unknown");
        event.setRole(role);
        event.setClientType(StringUtils.hasText(clientType) ? clientType.trim().toUpperCase() : "UNKNOWN");
        event.setClientVersion(StringUtils.hasText(clientVersion) ? clientVersion.trim() : null);
        event.setDeviceId(StringUtils.hasText(deviceId) ? deviceId.trim() : null);
        event.setDeviceRegId(deviceRegId);
        event.setDeviceName(StringUtils.hasText(deviceName) ? deviceName.trim() : null);
        event.setSessionId(StringUtils.hasText(sessionId) ? sessionId.trim() : null);
        event.setIpAddress(StringUtils.hasText(ipAddress) ? ipAddress.trim() : null);
        return event;
    }
}
