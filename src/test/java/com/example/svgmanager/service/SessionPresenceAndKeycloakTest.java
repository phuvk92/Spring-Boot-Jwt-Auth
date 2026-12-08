package com.example.svgmanager.service;

import com.example.svgmanager.dto.response.KeycloakSessionInfo;
import com.example.svgmanager.entity.DeviceStatus;
import com.example.svgmanager.entity.Role;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.entity.UserDevice;
import com.example.svgmanager.service.KeycloakSessionService.SessionSnapshot;
import com.example.svgmanager.service.impl.KeycloakSessionServiceImpl;
import com.example.svgmanager.service.impl.SessionPresenceEvaluator;
import com.example.svgmanager.service.impl.SessionPresenceEvaluator.DeviceEvaluation;
import com.example.svgmanager.service.impl.SessionPresenceEvaluator.UserEvaluation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SessionPresenceAndKeycloakTest {

    private final SessionPresenceEvaluator evaluator = new SessionPresenceEvaluator(90);

    @Test
    @DisplayName("Keycloak sync disabled -> returns unverified snapshot (UNKNOWN)")
    void keycloakSyncDisabled_ReturnsUnverified() {
        KeycloakSessionServiceImpl svc = new KeycloakSessionServiceImpl(
                false, "http://kc:8180", null, "admin", "admin", "cutting", 10, RestClient.builder().build());

        SessionSnapshot snapshot = svc.getSnapshot();

        assertThat(snapshot.verified()).isFalse();
        assertThat(snapshot.bySessionId()).isEmpty();
    }

    @Test
    @DisplayName("Keycloak unreachable -> retries and gracefully returns verified=false without throwing")
    void keycloakUnreachable_ReturnsUnverified() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakSessionServiceImpl svc = new KeycloakSessionServiceImpl(
                true, "http://kc:8180", null, "admin", "admin", "cutting", 10, builder.build());

        server.expect(requestTo("http://kc:8180/realms/master/protocol/openid-connect/token"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo("http://kc:8180/realms/master/protocol/openid-connect/token"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        SessionSnapshot snapshot = svc.getSnapshot();

        assertThat(snapshot.verified()).isFalse();
        server.verify();
    }

    @Test
    @DisplayName("Keycloak fetches active + offline sessions and caches snapshot until evictCache")
    void keycloakFetchesAndCachesSessions() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakSessionServiceImpl svc = new KeycloakSessionServiceImpl(
                true, "http://kc:8180", null, "admin", "admin", "cutting", 30, builder.build());

        long nowMs = Instant.now().toEpochMilli();

        server.expect(requestTo("http://kc:8180/realms/master/protocol/openid-connect/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"adm-tok\",\"expires_in\":60}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://kc:8180/admin/realms/cutting/client-session-stats"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[{\"id\":\"client-uuid-1\",\"clientId\":\"cutting-manager-web\",\"active\":1,\"offline\":1}]",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://kc:8180/admin/realms/cutting/clients/client-uuid-1/user-sessions?first=0&max=500"))
                .andRespond(withSuccess("[{\"id\":\"sid-web-1\",\"userId\":\"kc-admin\",\"username\":\"admin\",\"ipAddress\":\"10.0.0.1\",\"start\":" + nowMs + ",\"lastAccess\":" + nowMs + ",\"rememberMe\":false}]",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://kc:8180/admin/realms/cutting/clients/client-uuid-1/offline-sessions?first=0&max=500"))
                .andRespond(withSuccess("[{\"id\":\"sid-app-1\",\"userId\":\"kc-phu\",\"username\":\"phuvk1\",\"ipAddress\":\"10.0.0.2\",\"start\":" + nowMs + ",\"lastAccess\":" + nowMs + ",\"rememberMe\":true}]",
                        MediaType.APPLICATION_JSON));

        SessionSnapshot s1 = svc.getSnapshot();
        SessionSnapshot s2 = svc.getSnapshot(); // served from cache

        assertThat(s1.verified()).isTrue();
        assertThat(s1.bySessionId()).containsKeys("sid-web-1", "sid-app-1");
        assertThat(s2).isSameAs(s1);
        server.verify();
    }

    @Test
    @DisplayName("Device & Session state machine separates deviceStatus, sessionStatus, and presenceStatus")
    void stateMachineSeparatesDeviceSessionAndPresence() {
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);

        User user = User.builder()
                .id(9L)
                .username("phuvk1")
                .keycloakUserId("kc-phu")
                .role(Role.USER)
                .enabled(true)
                .build();
        user.setLastLoginAt(nowUtc.minusMinutes(10));
        user.setLastSeenAt(nowUtc.minusSeconds(20));

        // 1. ACTIVE device + AUTHENTICATED session + recent heartbeat -> ONLINE
        UserDevice onlineDevice = UserDevice.register(user, "dev-1", "PC-1", "Windows", "1.1.1.1", "sid-app-1", nowUtc.minusMinutes(10));
        onlineDevice.setLastSeenAt(nowUtc.minusSeconds(15));

        KeycloakSessionInfo appSession = new KeycloakSessionInfo(
                "sid-app-1", "kc-phu", "phuvk1", "cutting-manager-web", "CUTTING_APP",
                "1.1.1.1", nowUtc.minusMinutes(10), nowUtc.minusMinutes(10), true, true);
        SessionSnapshot snapshot = new SessionSnapshot(
                true,
                nowUtc,
                Map.of("sid-app-1", appSession),
                Map.of("kc-phu", List.of(appSession)),
                Map.of("phuvk1", List.of(appSession))
        );

        DeviceEvaluation evalOnline = evaluator.evaluateDevice(onlineDevice, snapshot);
        assertThat(evalOnline.deviceStatus()).isEqualTo("ACTIVE");
        assertThat(evalOnline.sessionStatus()).isEqualTo("AUTHENTICATED");
        assertThat(evalOnline.presenceStatus()).isEqualTo("ONLINE");

        // 2. Same active session, stale heartbeat (> 90s) -> AUTHENTICATED + OFFLINE
        onlineDevice.setLastSeenAt(nowUtc.minusSeconds(180));
        DeviceEvaluation evalOffline = evaluator.evaluateDevice(onlineDevice, snapshot);
        assertThat(evalOffline.deviceStatus()).isEqualTo("ACTIVE");
        assertThat(evalOffline.sessionStatus()).isEqualTo("AUTHENTICATED");
        assertThat(evalOffline.presenceStatus()).isEqualTo("OFFLINE");

        // 3. Logged out device -> ACTIVE + LOGGED_OUT + OFFLINE
        UserDevice loggedOutDevice = UserDevice.register(user, "dev-2", "PC-2", "Windows", "1.1.1.2", null, nowUtc.minusDays(1));
        loggedOutDevice.setLastSessionStatus("LOGGED_OUT");
        loggedOutDevice.setLastLogoutAt(nowUtc.minusMinutes(5));
        DeviceEvaluation evalLoggedOut = evaluator.evaluateDevice(loggedOutDevice, snapshot);
        assertThat(evalLoggedOut.deviceStatus()).isEqualTo("ACTIVE");
        assertThat(evalLoggedOut.sessionStatus()).isEqualTo("LOGGED_OUT");
        assertThat(evalLoggedOut.presenceStatus()).isEqualTo("OFFLINE");

        // 4. Revoked device -> REVOKED + REVOKED + OFFLINE
        UserDevice revokedDevice = UserDevice.register(user, "dev-3", "PC-3", "Windows", "1.1.1.3", null, nowUtc.minusDays(2));
        revokedDevice.setStatus(DeviceStatus.REVOKED);
        DeviceEvaluation evalRevoked = evaluator.evaluateDevice(revokedDevice, snapshot);
        assertThat(evalRevoked.deviceStatus()).isEqualTo("REVOKED");
        assertThat(evalRevoked.sessionStatus()).isEqualTo("REVOKED");
        assertThat(evalRevoked.presenceStatus()).isEqualTo("OFFLINE");

        // 5. Unverified Keycloak -> UNKNOWN
        DeviceEvaluation evalUnknown = evaluator.evaluateDevice(onlineDevice, SessionSnapshot.unverified(nowUtc));
        assertThat(evalUnknown.deviceStatus()).isEqualTo("ACTIVE");
        assertThat(evalUnknown.sessionStatus()).isEqualTo("UNKNOWN");
        assertThat(evalUnknown.presenceStatus()).isEqualTo("UNKNOWN");

        // 6. User evaluation includes active session clientTypes & count
        onlineDevice.setLastSeenAt(nowUtc.minusSeconds(10));
        UserEvaluation userEval = evaluator.evaluateUser(user, List.of(onlineDevice), snapshot);
        assertThat(userEval.sessionStatus()).isEqualTo("AUTHENTICATED");
        assertThat(userEval.presenceStatus()).isEqualTo("ONLINE");
        assertThat(userEval.activeSessionCount()).isEqualTo(1);
        assertThat(userEval.clientTypes()).containsExactly("CUTTING_APP");
    }
}
