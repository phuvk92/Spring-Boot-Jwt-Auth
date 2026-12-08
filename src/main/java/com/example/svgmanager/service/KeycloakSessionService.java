package com.example.svgmanager.service;

import com.example.svgmanager.dto.response.KeycloakSessionInfo;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public interface KeycloakSessionService {

    record SessionSnapshot(
            boolean verified,
            LocalDateTime checkedAt,
            Map<String, KeycloakSessionInfo> bySessionId,
            Map<String, List<KeycloakSessionInfo>> byKeycloakUserId,
            Map<String, List<KeycloakSessionInfo>> byUsername
    ) {
        public static SessionSnapshot unverified(LocalDateTime checkedAt) {
            return new SessionSnapshot(
                    false,
                    checkedAt,
                    Collections.emptyMap(),
                    Collections.emptyMap(),
                    Collections.emptyMap()
            );
        }
    }

    SessionSnapshot getSnapshot();

    void evictCache();
}
