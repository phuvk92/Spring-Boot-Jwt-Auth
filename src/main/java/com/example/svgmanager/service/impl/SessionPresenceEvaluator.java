package com.example.svgmanager.service.impl;

import com.example.svgmanager.dto.response.KeycloakSessionInfo;
import com.example.svgmanager.entity.DeviceStatus;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.entity.UserDevice;
import com.example.svgmanager.service.KeycloakSessionService.SessionSnapshot;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;

@Component
public class SessionPresenceEvaluator {

    private final long onlineTimeoutSeconds;

    public SessionPresenceEvaluator(
            @Value("${app.presence.online-timeout-seconds:90}") long onlineTimeoutSeconds
    ) {
        this.onlineTimeoutSeconds = Math.max(15L, onlineTimeoutSeconds);
    }

    public long getOnlineTimeoutSeconds() {
        return onlineTimeoutSeconds;
    }

    public record DeviceEvaluation(
            String deviceStatus,
            String sessionStatus,
            String presenceStatus,
            LocalDateTime sessionStartedAt,
            LocalDateTime sessionLastAccessAt,
            LocalDateTime checkedAt,
            boolean sessionVerified
    ) {
    }

    public record UserEvaluation(
            String sessionStatus,
            String presenceStatus,
            int activeSessionCount,
            LocalDateTime sessionStartedAt,
            LocalDateTime sessionLastAccessAt,
            List<String> clientTypes,
            List<KeycloakSessionInfo> activeSessions,
            LocalDateTime checkedAt,
            boolean sessionVerified
    ) {
    }

    public DeviceEvaluation evaluateDevice(UserDevice device, SessionSnapshot snapshot) {
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime checkedAt = snapshot != null && snapshot.checkedAt() != null ? snapshot.checkedAt() : nowUtc;
        boolean verified = snapshot != null && snapshot.verified();

        if (device == null) {
            return new DeviceEvaluation("UNKNOWN", "UNKNOWN", "UNKNOWN", null, null, checkedAt, verified);
        }

        String deviceStatus = device.getStatus() != null ? device.getStatus().name() : "UNKNOWN";
        if (device.getStatus() == DeviceStatus.REVOKED) {
            return new DeviceEvaluation("REVOKED", "REVOKED", "OFFLINE", null, null, checkedAt, verified);
        }

        if (!verified) {
            return new DeviceEvaluation(deviceStatus, "UNKNOWN", "UNKNOWN", null, null, checkedAt, false);
        }

        String sid = device.getKeycloakSessionId();
        KeycloakSessionInfo sessionInfo = StringUtils.hasText(sid) ? snapshot.bySessionId().get(sid) : null;

        if (sessionInfo != null) {
            LocalDateTime effectiveSeen = maxDateTime(device.getLastSeenAt(), sessionInfo.lastAccessAt());
            boolean online = effectiveSeen != null && !effectiveSeen.isBefore(nowUtc.minusSeconds(onlineTimeoutSeconds));
            return new DeviceEvaluation(
                    deviceStatus,
                    "AUTHENTICATED",
                    online ? "ONLINE" : "OFFLINE",
                    sessionInfo.startedAt(),
                    sessionInfo.lastAccessAt(),
                    checkedAt,
                    true
            );
        }

        String sessionStatus;
        if (!StringUtils.hasText(sid)) {
            if ("REVOKED".equalsIgnoreCase(device.getLastSessionStatus())) {
                sessionStatus = "REVOKED";
            } else if ("EXPIRED".equalsIgnoreCase(device.getLastSessionStatus())) {
                sessionStatus = "EXPIRED";
            } else {
                sessionStatus = "LOGGED_OUT";
            }
        } else {
            // Had a sessionId bound, but it is no longer present in Keycloak
            sessionStatus = "LOGGED_OUT".equalsIgnoreCase(device.getLastSessionStatus()) ? "LOGGED_OUT" : "EXPIRED";
        }

        return new DeviceEvaluation(deviceStatus, sessionStatus, "OFFLINE", null, null, checkedAt, true);
    }

    public UserEvaluation evaluateUser(User user, List<UserDevice> userDevices, SessionSnapshot snapshot) {
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime checkedAt = snapshot != null && snapshot.checkedAt() != null ? snapshot.checkedAt() : nowUtc;
        boolean verified = snapshot != null && snapshot.verified();

        if (user == null) {
            return new UserEvaluation("UNKNOWN", "UNKNOWN", 0, null, null, List.of(), List.of(), checkedAt, verified);
        }

        if (!verified) {
            String fallbackSession = !user.isEnabled() ? "REVOKED" : "UNKNOWN";
            String fallbackPresence = !user.isEnabled() ? "OFFLINE" : "UNKNOWN";
            return new UserEvaluation(fallbackSession, fallbackPresence, 0, null, null, List.of(), List.of(), checkedAt, false);
        }

        Map<String, KeycloakSessionInfo> rawSessions = new LinkedHashMap<>();
        if (StringUtils.hasText(user.getKeycloakUserId())) {
            List<KeycloakSessionInfo> byKc = snapshot.byKeycloakUserId().get(user.getKeycloakUserId());
            if (byKc != null) {
                for (KeycloakSessionInfo s : byKc) {
                    rawSessions.putIfAbsent(s.sessionId(), s);
                }
            }
        }
        if (StringUtils.hasText(user.getUsername())) {
            List<KeycloakSessionInfo> byName = snapshot.byUsername().get(user.getUsername().trim().toLowerCase(Locale.ROOT));
            if (byName != null) {
                for (KeycloakSessionInfo s : byName) {
                    rawSessions.putIfAbsent(s.sessionId(), s);
                }
            }
        }

        Set<String> deviceSessionIds = new HashSet<>();
        LocalDateTime maxDeviceSeen = null;
        if (userDevices != null) {
            for (UserDevice d : userDevices) {
                if (d.getStatus() == DeviceStatus.ACTIVE && StringUtils.hasText(d.getKeycloakSessionId())) {
                    deviceSessionIds.add(d.getKeycloakSessionId());
                    if (rawSessions.containsKey(d.getKeycloakSessionId())) {
                        maxDeviceSeen = maxDateTime(maxDeviceSeen, d.getLastSeenAt());
                    }
                }
            }
        }

        List<KeycloakSessionInfo> resolvedSessions = new ArrayList<>(rawSessions.size());
        Set<String> clientTypeSet = new LinkedHashSet<>();
        LocalDateTime latestStartedAt = null;
        LocalDateTime latestLastAccessAt = null;

        for (KeycloakSessionInfo s : rawSessions.values()) {
            String effectiveClientType = deviceSessionIds.contains(s.sessionId())
                    ? "CUTTING_APP"
                    : (StringUtils.hasText(s.clientType()) ? s.clientType() : "WEB");
            KeycloakSessionInfo normalized = new KeycloakSessionInfo(
                    s.sessionId(),
                    s.keycloakUserId(),
                    s.username(),
                    s.clientId(),
                    effectiveClientType,
                    s.ipAddress(),
                    s.startedAt(),
                    s.lastAccessAt(),
                    s.rememberMe(),
                    s.offline()
            );
            resolvedSessions.add(normalized);
            clientTypeSet.add(effectiveClientType);
            latestStartedAt = maxDateTime(latestStartedAt, normalized.startedAt());
            latestLastAccessAt = maxDateTime(latestLastAccessAt, normalized.lastAccessAt());
        }

        if (!resolvedSessions.isEmpty()) {
            LocalDateTime effectiveSeen = maxDateTime(
                    user.getLastSeenAt(),
                    maxDateTime(maxDeviceSeen, latestLastAccessAt)
            );
            boolean online = effectiveSeen != null && !effectiveSeen.isBefore(nowUtc.minusSeconds(onlineTimeoutSeconds));
            return new UserEvaluation(
                    "AUTHENTICATED",
                    online ? "ONLINE" : "OFFLINE",
                    resolvedSessions.size(),
                    latestStartedAt,
                    latestLastAccessAt,
                    List.copyOf(clientTypeSet),
                    List.copyOf(resolvedSessions),
                    checkedAt,
                    true
            );
        }

        // No active Keycloak sessions found
        String sessionStatus;
        if (!user.isEnabled()) {
            sessionStatus = "REVOKED";
        } else if (user.isExpired()) {
            sessionStatus = "EXPIRED";
        } else if (user.getLastLogoutAt() != null
                && (user.getLastLoginAt() == null || !user.getLastLogoutAt().isBefore(user.getLastLoginAt()))) {
            sessionStatus = "LOGGED_OUT";
        } else if (user.getLastLoginAt() != null) {
            sessionStatus = "EXPIRED";
        } else {
            sessionStatus = "LOGGED_OUT";
        }

        return new UserEvaluation(
                sessionStatus,
                "OFFLINE",
                0,
                null,
                null,
                List.of(),
                List.of(),
                checkedAt,
                true
        );
    }

    private static LocalDateTime maxDateTime(LocalDateTime a, LocalDateTime b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.isAfter(b) ? a : b;
    }
}
