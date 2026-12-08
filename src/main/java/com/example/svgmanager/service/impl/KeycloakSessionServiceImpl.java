package com.example.svgmanager.service.impl;

import com.example.svgmanager.dto.response.KeycloakSessionInfo;
import com.example.svgmanager.service.KeycloakSessionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class KeycloakSessionServiceImpl implements KeycloakSessionService {

    private static final Logger log = LoggerFactory.getLogger(KeycloakSessionServiceImpl.class);
    private static final int PAGE_SIZE = 500;

    private final boolean syncEnabled;
    private final String baseUrl;
    private final String adminUrl;
    private final String adminUsername;
    private final String adminPassword;
    private final String realm;
    private final long cacheMillis;
    private final RestClient restClient;

    private volatile CachedSnapshot cachedSnapshot;
    private final Object snapshotLock = new Object();

    private volatile String cachedAdminToken;
    private volatile long adminTokenExpiresAtMillis;
    private final Object tokenLock = new Object();

    private record CachedSnapshot(SessionSnapshot snapshot, long expiresAtMillis) {
    }

    @Autowired
    public KeycloakSessionServiceImpl(
            @Value("${app.keycloak.sync-enabled:true}") boolean syncEnabled,
            @Value("${app.keycloak.base-url:${KEYCLOAK_BASE_URL:http://localhost:8180}}") String baseUrl,
            @Value("${app.keycloak.admin-url:${KEYCLOAK_ADMIN_URL:}}") String adminUrl,
            @Value("${app.keycloak.admin-username:${KEYCLOAK_ADMIN_USERNAME:admin}}") String adminUsername,
            @Value("${app.keycloak.admin-password:${KEYCLOAK_ADMIN_PASSWORD:admin}}") String adminPassword,
            @Value("${app.keycloak.realm:${KEYCLOAK_REALM:cutting}}") String realm,
            @Value("${app.presence.keycloak-cache-seconds:10}") long cacheSeconds,
            @Value("${app.presence.keycloak-timeout-ms:2500}") int timeoutMs
    ) {
        this.syncEnabled = syncEnabled;
        this.baseUrl = baseUrl;
        this.adminUrl = adminUrl;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
        this.realm = realm;
        this.cacheMillis = Math.max(0, cacheSeconds) * 1000L;
        int effectiveTimeout = Math.max(500, timeoutMs);
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(effectiveTimeout);
        requestFactory.setReadTimeout(effectiveTimeout);
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    public KeycloakSessionServiceImpl(
            boolean syncEnabled,
            String baseUrl,
            String adminUrl,
            String adminUsername,
            String adminPassword,
            String realm,
            long cacheSeconds,
            RestClient restClient
    ) {
        this.syncEnabled = syncEnabled;
        this.baseUrl = baseUrl;
        this.adminUrl = adminUrl;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
        this.realm = realm;
        this.cacheMillis = Math.max(0, cacheSeconds) * 1000L;
        this.restClient = restClient;
    }

    @Override
    public SessionSnapshot getSnapshot() {
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
        if (!syncEnabled) {
            return SessionSnapshot.unverified(nowUtc);
        }

        long nowMillis = System.currentTimeMillis();
        CachedSnapshot current = cachedSnapshot;
        if (current != null && cacheMillis > 0 && current.expiresAtMillis() > nowMillis) {
            return current.snapshot();
        }

        synchronized (snapshotLock) {
            current = cachedSnapshot;
            nowMillis = System.currentTimeMillis();
            if (current != null && cacheMillis > 0 && current.expiresAtMillis() > nowMillis) {
                return current.snapshot();
            }

            SessionSnapshot fetched = fetchSnapshotWithRetry();
            if (fetched.verified() && cacheMillis > 0) {
                cachedSnapshot = new CachedSnapshot(fetched, System.currentTimeMillis() + cacheMillis);
            } else if (!fetched.verified()) {
                // Do not cache failures long-term; clear so next call retries promptly
                cachedSnapshot = null;
            }
            return fetched;
        }
    }

    @Override
    public void evictCache() {
        cachedSnapshot = null;
    }

    private SessionSnapshot fetchSnapshotWithRetry() {
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                return fetchSnapshotFromKeycloak();
            } catch (HttpClientErrorException.Unauthorized e) {
                log.warn("[KEYCLOAK_SESSION_SNAPSHOT] Admin token rejected on attempt {}: {}", attempt, e.getMessage());
                invalidateAdminToken();
            } catch (Exception e) {
                log.warn("[KEYCLOAK_SESSION_SNAPSHOT] Attempt {} failed: {}", attempt, e.getMessage());
                if (attempt == 1) {
                    invalidateAdminToken();
                }
            }
        }
        return SessionSnapshot.unverified(LocalDateTime.now(ZoneOffset.UTC));
    }

    @SuppressWarnings("unchecked")
    private SessionSnapshot fetchSnapshotFromKeycloak() {
        String adminToken = getAdminAccessToken();
        String effectiveBaseUrl = resolveBaseUrl();
        LocalDateTime checkedAt = LocalDateTime.now(ZoneOffset.UTC);

        String statsUrl = effectiveBaseUrl + "/admin/realms/" + realm + "/client-session-stats";
        ResponseEntity<List> statsResp = restClient.get()
                .uri(statsUrl)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .retrieve()
                .toEntity(List.class);

        Map<String, KeycloakSessionInfo> bySessionId = new LinkedHashMap<>();
        Map<String, List<KeycloakSessionInfo>> byUserId = new HashMap<>();
        Map<String, List<KeycloakSessionInfo>> byUsername = new HashMap<>();

        List<?> clients = statsResp.getBody() != null ? statsResp.getBody() : Collections.emptyList();
        for (Object item : clients) {
            if (!(item instanceof Map<?, ?> clientMap)) {
                continue;
            }
            String clientUuid = asString(clientMap.get("id"));
            String clientId = asString(clientMap.get("clientId"));
            long activeCount = asLong(clientMap.get("active"));
            long offlineCount = asLong(clientMap.get("offline"));
            if (!StringUtils.hasText(clientUuid)) {
                continue;
            }

            if (activeCount > 0) {
                fetchClientSessions(effectiveBaseUrl, adminToken, clientUuid, clientId, false, bySessionId, byUserId, byUsername);
            }
            if (offlineCount > 0) {
                fetchClientSessions(effectiveBaseUrl, adminToken, clientUuid, clientId, true, bySessionId, byUserId, byUsername);
            }
        }

        return new SessionSnapshot(
                true,
                checkedAt,
                Collections.unmodifiableMap(bySessionId),
                Collections.unmodifiableMap(byUserId),
                Collections.unmodifiableMap(byUsername)
        );
    }

    private void fetchClientSessions(
            String effectiveBaseUrl,
            String adminToken,
            String clientUuid,
            String clientId,
            boolean offline,
            Map<String, KeycloakSessionInfo> bySessionId,
            Map<String, List<KeycloakSessionInfo>> byUserId,
            Map<String, List<KeycloakSessionInfo>> byUsername
    ) {
        String segment = offline ? "offline-sessions" : "user-sessions";
        int first = 0;
        while (true) {
            String url = effectiveBaseUrl + "/admin/realms/" + realm + "/clients/" + clientUuid
                    + "/" + segment + "?first=" + first + "&max=" + PAGE_SIZE;
            ResponseEntity<List> resp = restClient.get()
                    .uri(url)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .retrieve()
                    .toEntity(List.class);

            List<?> rows = resp.getBody();
            if (rows == null || rows.isEmpty()) {
                break;
            }

            for (Object row : rows) {
                if (!(row instanceof Map<?, ?> map)) {
                    continue;
                }
                String sessionId = asString(map.get("id"));
                if (!StringUtils.hasText(sessionId)) {
                    continue;
                }
                String keycloakUserId = asString(map.get("userId"));
                String username = asString(map.get("username"));
                String ipAddress = asString(map.get("ipAddress"));
                LocalDateTime startedAt = fromEpochMillis(asLong(map.get("start")));
                LocalDateTime lastAccessAt = fromEpochMillis(asLong(map.get("lastAccess")));
                boolean rememberMe = Boolean.TRUE.equals(map.get("rememberMe")) || offline;
                String inferredClientType = inferClientType(clientId, rememberMe);

                KeycloakSessionInfo info = new KeycloakSessionInfo(
                        sessionId,
                        keycloakUserId,
                        username,
                        clientId,
                        inferredClientType,
                        ipAddress,
                        startedAt,
                        lastAccessAt,
                        rememberMe,
                        offline
                );

                // Prefer non-offline entry if duplicate sessionId appears
                KeycloakSessionInfo existing = bySessionId.get(sessionId);
                if (existing == null || (existing.offline() && !offline)) {
                    bySessionId.put(sessionId, info);
                }

                if (StringUtils.hasText(keycloakUserId)) {
                    List<KeycloakSessionInfo> userList = byUserId.computeIfAbsent(keycloakUserId, k -> new ArrayList<>());
                    if (userList.stream().noneMatch(s -> s.sessionId().equals(sessionId))) {
                        userList.add(info);
                    }
                }
                if (StringUtils.hasText(username)) {
                    String lower = username.trim().toLowerCase(Locale.ROOT);
                    List<KeycloakSessionInfo> nameList = byUsername.computeIfAbsent(lower, k -> new ArrayList<>());
                    if (nameList.stream().noneMatch(s -> s.sessionId().equals(sessionId))) {
                        nameList.add(info);
                    }
                }
            }

            if (rows.size() < PAGE_SIZE) {
                break;
            }
            first += PAGE_SIZE;
        }
    }

    private String getAdminAccessToken() {
        long now = System.currentTimeMillis();
        String existing = cachedAdminToken;
        if (existing != null && adminTokenExpiresAtMillis > now) {
            return existing;
        }

        synchronized (tokenLock) {
            now = System.currentTimeMillis();
            if (cachedAdminToken != null && adminTokenExpiresAtMillis > now) {
                return cachedAdminToken;
            }

            String tokenUri = resolveBaseUrl() + "/realms/master/protocol/openid-connect/token";
            MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
            formData.add("grant_type", "password");
            formData.add("client_id", "admin-cli");
            formData.add("username", adminUsername);
            formData.add("password", adminPassword);

            ResponseEntity<Map> response = restClient.post()
                    .uri(tokenUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(formData)
                    .retrieve()
                    .toEntity(Map.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                String token = asString(response.getBody().get("access_token"));
                long expiresIn = asLong(response.getBody().get("expires_in"));
                long ttlMs = Math.max(10L, (expiresIn > 30 ? expiresIn - 30 : expiresIn)) * 1000L;
                cachedAdminToken = token;
                adminTokenExpiresAtMillis = System.currentTimeMillis() + ttlMs;
                return token;
            }
            throw new IllegalStateException("Failed to obtain Keycloak admin token");
        }
    }

    private void invalidateAdminToken() {
        synchronized (tokenLock) {
            cachedAdminToken = null;
            adminTokenExpiresAtMillis = 0L;
        }
    }

    private String resolveBaseUrl() {
        if (StringUtils.hasText(adminUrl)) {
            return adminUrl.replaceAll("/+$", "");
        }
        if (StringUtils.hasText(baseUrl)) {
            return baseUrl.replaceAll("/+$", "");
        }
        return "http://localhost:8180";
    }

    private static String inferClientType(String clientId, boolean rememberMe) {
        if (StringUtils.hasText(clientId)) {
            String lower = clientId.toLowerCase(Locale.ROOT);
            if (lower.contains("desktop") || lower.contains("cutting-app") || lower.contains("client")) {
                return "CUTTING_APP";
            }
        }
        return rememberMe ? "CUTTING_APP" : "WEB";
    }

    private static LocalDateTime fromEpochMillis(long epochMillis) {
        if (epochMillis <= 0) {
            return null;
        }
        return Instant.ofEpochMilli(epochMillis).atZone(ZoneOffset.UTC).toLocalDateTime();
    }

    private static String asString(Object v) {
        return v != null ? String.valueOf(v) : null;
    }

    private static long asLong(Object v) {
        if (v instanceof Number n) {
            return n.longValue();
        }
        if (v instanceof String s && StringUtils.hasText(s)) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return 0L;
    }
}
