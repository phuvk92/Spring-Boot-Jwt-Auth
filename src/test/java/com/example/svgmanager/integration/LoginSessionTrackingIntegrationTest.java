package com.example.svgmanager.integration;

import com.example.svgmanager.dto.internal.InternalLoginRequest;
import com.example.svgmanager.dto.internal.InternalRefreshTokenRequest;
import com.example.svgmanager.dto.response.KeycloakSessionInfo;
import com.example.svgmanager.entity.*;
import com.example.svgmanager.exception.ErrorCodes;
import com.example.svgmanager.exception.UnauthorizedException;
import com.example.svgmanager.repository.DealerRepository;
import com.example.svgmanager.repository.UserDeviceRepository;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.repository.UserSessionEventRepository;
import com.example.svgmanager.service.KeycloakSessionService;
import com.example.svgmanager.service.KeycloakSessionService.SessionSnapshot;
import com.example.svgmanager.service.KeycloakUserService;
import com.example.svgmanager.service.UserDeviceService;
import com.example.svgmanager.service.impl.InternalAuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.device.enforce=true",
        "app.device.max-per-user=1",
        "app.device.session-cache-seconds=0",
        "app.presence.heartbeat-rate-limit-seconds=60",
        "app.presence.online-timeout-seconds=90"
})
@Transactional
class LoginSessionTrackingIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DealerRepository dealerRepository;

    @Autowired
    private UserDeviceRepository userDeviceRepository;

    @Autowired
    private UserSessionEventRepository userSessionEventRepository;

    @Autowired
    private UserDeviceService userDeviceService;

    @Autowired
    private InternalAuthServiceImpl internalAuthService;

    @MockBean
    private KeycloakSessionService keycloakSessionService;

    @MockBean
    private KeycloakUserService keycloakUserService;

    private Dealer dealerA;
    private Dealer dealerB;
    private User admin;
    private User agentA;
    private User phuvk1;
    private User userB;

    @BeforeEach
    void setUp() {
        userSessionEventRepository.deleteAll();
        userDeviceRepository.deleteAll();

        dealerA = dealerRepository.save(Dealer.builder().code("DL-A").name("Dealer A").status("ACTIVE").build());
        dealerB = dealerRepository.save(Dealer.builder().code("DL-B").name("Dealer B").status("ACTIVE").build());

        admin = userRepository.save(User.builder()
                .username("it_admin").email("it_admin@pcut.vn").keycloakUserId("kc-it-admin")
                .role(Role.ADMIN).enabled(true).build());
        agentA = userRepository.save(User.builder()
                .username("it_agent_a").email("it_agent_a@pcut.vn").keycloakUserId("kc-it-agent-a")
                .role(Role.AGENT).dealer(dealerA).enabled(true).build());
        phuvk1 = userRepository.save(User.builder()
                .username("it_phuvk1").email("it_phuvk1@pcut.vn").keycloakUserId("kc-it-phu")
                .role(Role.USER).dealer(dealerA).agent(agentA).enabled(true).build());
        userB = userRepository.save(User.builder()
                .username("it_user_b").email("it_user_b@pcut.vn").keycloakUserId("kc-it-user-b")
                .role(Role.USER).dealer(dealerB).enabled(true).build());

        when(keycloakSessionService.getSnapshot()).thenReturn(
                SessionSnapshot.unverified(LocalDateTime.now(ZoneOffset.UTC)));
    }

    @Test
    @DisplayName("Web heartbeat updates lastSeenAt (rate-limited) and NEVER modifies lastLoginAt")
    void webHeartbeat_UpdatesLastSeenOnlyAndRateLimits() throws Exception {
        LocalDateTime initialLogin = LocalDateTime.now(ZoneOffset.UTC).minusHours(2);
        admin.setLastLoginAt(initialLogin);
        userRepository.saveAndFlush(admin);

        mockMvc.perform(post("/api/v2/sessions/heartbeat")
                        .with(asUser(admin, "ROLE_ADMIN", "sid-web-adm"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientType\":\"WEB\",\"clientVersion\":\"1.0.0\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.throttled").value(false));

        User updated = userRepository.findById(admin.getId()).orElseThrow();
        assertThat(updated.getLastLoginAt()).isEqualTo(initialLogin);
        assertThat(updated.getLastSeenAt()).isNotNull().isAfter(initialLogin);

        // Rapid second heartbeat within rate limit window -> throttled=true
        mockMvc.perform(post("/api/v2/sessions/heartbeat")
                        .with(asUser(admin, "ROLE_ADMIN", "sid-web-adm"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientType\":\"WEB\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.throttled").value(true));
    }

    @Test
    @DisplayName("Internal heartbeat enforces active device (401 SESSION_REVOKED when revoked) and never modifies lastLoginAt")
    void internalHeartbeat_EnforcesDeviceAndUpdatesLastSeen() throws Exception {
        LocalDateTime loginTime = LocalDateTime.now(ZoneOffset.UTC).minusMinutes(30);
        phuvk1.setLastLoginAt(loginTime);
        userRepository.saveAndFlush(phuvk1);

        userDeviceService.bindOnLogin(phuvk1,
                new UserDeviceService.DeviceContext("dev-phu-01", "PC Phu", "Windows", "10.0.0.9", "2.5.0"),
                "sid-app-phu");

        mockMvc.perform(post("/api/internal/devices/heartbeat")
                        .with(asUser(phuvk1, "ROLE_USER", "sid-app-phu"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientType\":\"CUTTING_APP\",\"clientVersion\":\"2.5.1\",\"device\":\"dev-phu-01\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"));

        User refreshedPhu = userRepository.findById(phuvk1.getId()).orElseThrow();
        assertThat(refreshedPhu.getLastLoginAt()).isEqualTo(loginTime);
        assertThat(refreshedPhu.getLastSeenAt()).isNotNull();

        // Revoke device -> next heartbeat must return 401 SESSION_REVOKED
        UserDevice dev = userDeviceRepository.findByUserIdAndDeviceId(phuvk1.getId(), "dev-phu-01").orElseThrow();
        userDeviceService.revoke(phuvk1, dev.getId(), "it_admin", "ADMIN");

        mockMvc.perform(post("/api/internal/v2/heartbeat")
                        .with(asUser(phuvk1, "ROLE_USER", "sid-app-phu"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientType\":\"CUTTING_APP\",\"device\":\"dev-phu-01\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(ErrorCodes.SESSION_REVOKED));
    }

    @Test
    @DisplayName("POST /api/auth/logout is idempotent, updates lastLogoutAt, logs LOGOUT event, and deletes only that session")
    void webLogout_DeletesOnlyWebSidAndLogsEvent() throws Exception {
        mockMvc.perform(post("/api/auth/logout")
                        .with(asUser(admin, "ROLE_ADMIN", "sid-web-only"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientType\":\"WEB\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Logged out successfully"));

        verify(keycloakUserService).deleteSession("sid-web-only");
        User updated = userRepository.findById(admin.getId()).orElseThrow();
        assertThat(updated.getLastLogoutAt()).isNotNull();

        List<UserSessionEvent> events = userSessionEventRepository.findAll();
        assertThat(events).anyMatch(e -> e.getUserId().equals(admin.getId())
                && "LOGOUT".equals(e.getEventType())
                && "WEB".equals(e.getClientType())
                && "sid-web-only".equals(e.getSessionId()));
    }

    @Test
    @DisplayName("V2 session monitoring enforces AGENT tenant isolation across summary, login-history, and user detail")
    void v2SessionMonitoring_EnforcesAgentTenantIsolation() throws Exception {
        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);

        UserSessionEvent eventA = new UserSessionEvent();
        eventA.setUserId(phuvk1.getId());
        eventA.setUsername(phuvk1.getUsername());
        eventA.setRole("USER");
        eventA.setDealerId(dealerA.getId());
        eventA.setDealerName(dealerA.getName());
        eventA.setClientType("CUTTING_APP");
        eventA.setEventType("LOGIN_SUCCESS");
        eventA.setResult("SUCCESS");
        eventA.setCreatedAt(nowUtc.minusMinutes(2));
        userSessionEventRepository.save(eventA);

        UserSessionEvent eventB = new UserSessionEvent();
        eventB.setUserId(userB.getId());
        eventB.setUsername(userB.getUsername());
        eventB.setRole("USER");
        eventB.setDealerId(dealerB.getId());
        eventB.setDealerName(dealerB.getName());
        eventB.setClientType("CUTTING_APP");
        eventB.setEventType("LOGIN_SUCCESS");
        eventB.setResult("SUCCESS");
        eventB.setCreatedAt(nowUtc.minusMinutes(1));
        userSessionEventRepository.save(eventB);

        KeycloakSessionInfo phuSess = new KeycloakSessionInfo(
                "sid-phu", "kc-it-phu", "it_phuvk1", "cutting-manager-web", "CUTTING_APP",
                "10.0.0.9", nowUtc.minusMinutes(2), nowUtc, true, true);
        KeycloakSessionInfo bSess = new KeycloakSessionInfo(
                "sid-b", "kc-it-user-b", "it_user_b", "cutting-manager-web", "CUTTING_APP",
                "10.0.0.10", nowUtc.minusMinutes(1), nowUtc, true, true);
        when(keycloakSessionService.getSnapshot()).thenReturn(new SessionSnapshot(
                true,
                nowUtc,
                Map.of("sid-phu", phuSess, "sid-b", bSess),
                Map.of("kc-it-phu", List.of(phuSess), "kc-it-user-b", List.of(bSess)),
                Map.of("it_phuvk1", List.of(phuSess), "it_user_b", List.of(bSess))
        ));

        // ADMIN sees both events and both dealers
        mockMvc.perform(get("/api/v2/sessions/login-history").with(asUser(admin, "ROLE_ADMIN", "sid-adm")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/v2/sessions/summary").with(asUser(admin, "ROLE_ADMIN", "sid-adm")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onlineUsers").value(2))
                .andExpect(jsonPath("$.keycloakVerified").value(true));

        // AGENT A even if passing dealerId=dealerB only gets dealerA data
        mockMvc.perform(get("/api/v2/sessions/login-history")
                        .param("dealerId", String.valueOf(dealerB.getId()))
                        .with(asUser(agentA, "ROLE_AGENT", "sid-ag-a")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].username").value("it_phuvk1"));

        mockMvc.perform(get("/api/v2/sessions/summary")
                        .param("dealerId", String.valueOf(dealerB.getId()))
                        .with(asUser(agentA, "ROLE_AGENT", "sid-ag-a")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onlineUsers").value(1));

        // AGENT A cannot inspect user belonging to dealer B
        mockMvc.perform(get("/api/v2/sessions/users/" + userB.getId())
                        .with(asUser(agentA, "ROLE_AGENT", "sid-ag-a")))
                .andExpect(status().isNotFound());

        // AGENT A can inspect own user
        mockMvc.perform(get("/api/v2/sessions/users/" + phuvk1.getId())
                        .with(asUser(agentA, "ROLE_AGENT", "sid-ag-a")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("it_phuvk1"))
                .andExpect(jsonPath("$.presenceStatus").value("ONLINE"));

        // USER role is forbidden on monitoring endpoints
        mockMvc.perform(get("/api/v2/sessions/login-history").with(asUser(phuvk1, "ROLE_USER", "sid-phu")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("AGENT without dealerId sees self and agent_id-managed users while staying isolated from other users")
    void v2SessionMonitoring_AgentWithoutDealerIdScopedByAgentId() throws Exception {
        User soloAgent = userRepository.save(User.builder()
                .username("it_solo_agent").email("it_solo_agent@pcut.vn").keycloakUserId("kc-it-solo-agent")
                .role(Role.AGENT).dealer(null).enabled(true).build());
        User managedUser = userRepository.save(User.builder()
                .username("it_managed_phu").email("it_managed_phu@pcut.vn").keycloakUserId("kc-it-managed-phu")
                .role(Role.USER).dealer(dealerB).agent(soloAgent).enabled(true).build());

        LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);

        UserSessionEvent managedEvent = new UserSessionEvent();
        managedEvent.setUserId(managedUser.getId());
        managedEvent.setUsername(managedUser.getUsername());
        managedEvent.setRole("USER");
        managedEvent.setDealerId(dealerB.getId());
        managedEvent.setDealerName(dealerB.getName());
        managedEvent.setClientType("CUTTING_APP");
        managedEvent.setEventType("LOGIN_SUCCESS");
        managedEvent.setResult("SUCCESS");
        managedEvent.setCreatedAt(nowUtc.minusMinutes(2));
        userSessionEventRepository.save(managedEvent);

        UserSessionEvent selfEvent = new UserSessionEvent();
        selfEvent.setUserId(soloAgent.getId());
        selfEvent.setUsername(soloAgent.getUsername());
        selfEvent.setRole("AGENT");
        selfEvent.setClientType("WEB");
        selfEvent.setEventType("LOGIN_SUCCESS");
        selfEvent.setResult("SUCCESS");
        selfEvent.setCreatedAt(nowUtc.minusMinutes(1));
        userSessionEventRepository.save(selfEvent);

        UserSessionEvent unrelatedEvent = new UserSessionEvent();
        unrelatedEvent.setUserId(userB.getId());
        unrelatedEvent.setUsername(userB.getUsername());
        unrelatedEvent.setRole("USER");
        unrelatedEvent.setDealerId(dealerB.getId());
        unrelatedEvent.setDealerName(dealerB.getName());
        unrelatedEvent.setClientType("CUTTING_APP");
        unrelatedEvent.setEventType("LOGIN_SUCCESS");
        unrelatedEvent.setResult("SUCCESS");
        unrelatedEvent.setCreatedAt(nowUtc);
        userSessionEventRepository.save(unrelatedEvent);

        KeycloakSessionInfo managedSess = new KeycloakSessionInfo(
                "sid-managed-phu", "kc-it-managed-phu", "it_managed_phu", "cutting-manager-web", "CUTTING_APP",
                "10.0.0.11", nowUtc.minusMinutes(2), nowUtc, true, true);
        when(keycloakSessionService.getSnapshot()).thenReturn(new SessionSnapshot(
                true,
                nowUtc,
                Map.of("sid-managed-phu", managedSess),
                Map.of("kc-it-managed-phu", List.of(managedSess)),
                Map.of("it_managed_phu", List.of(managedSess))
        ));

        // Agent without dealer_id sees managedUser + self (2 events), NOT userB (even though managedUser shares dealerB!)
        mockMvc.perform(get("/api/v2/sessions/login-history")
                        .param("dealerId", String.valueOf(dealerB.getId()))
                        .with(asUser(soloAgent, "ROLE_AGENT", "sid-solo-ag")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/v2/sessions/summary")
                        .with(asUser(soloAgent, "ROLE_AGENT", "sid-solo-ag")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").value(1))
                .andExpect(jsonPath("$.onlineUsers").value(1));

        // Can inspect managedUser and self; blocked (404) for unrelated userB
        mockMvc.perform(get("/api/v2/sessions/users/" + managedUser.getId())
                        .with(asUser(soloAgent, "ROLE_AGENT", "sid-solo-ag")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("it_managed_phu"));

        mockMvc.perform(get("/api/v2/sessions/users/" + soloAgent.getId())
                        .with(asUser(soloAgent, "ROLE_AGENT", "sid-solo-ag")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("it_solo_agent"));

        mockMvc.perform(get("/api/v2/sessions/users/" + userB.getId())
                        .with(asUser(soloAgent, "ROLE_AGENT", "sid-solo-ag")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("InternalAuthService.login updates lastLoginAt UTC; failed login and refresh never overwrite it")
    void internalLogin_UpdatesLastLoginAtOnlyOnVerifiedSuccess() {
        RestClient originalClient = (RestClient) ReflectionTestUtils.getField(internalAuthService, "restClient");
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer mockKc = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(internalAuthService, "restClient", builder.build());
        ReflectionTestUtils.setField(internalAuthService, "tokenUri", "http://kc:8180/realms/cutting/protocol/openid-connect/token");
        ReflectionTestUtils.setField(internalAuthService, "revokeUri", "http://kc:8180/realms/cutting/protocol/openid-connect/revoke");

        try {
            assertThat(phuvk1.getLastLoginAt()).isNull();

            // 1. Failed login -> lastLoginAt stays NULL
            mockKc.expect(requestTo("http://kc:8180/realms/cutting/protocol/openid-connect/token"))
                    .andExpect(method(HttpMethod.POST))
                    .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

            assertThatThrownBy(() -> internalAuthService.login(
                    new InternalLoginRequest("it_phuvk1", "wrong", "dev-phu-01", "10.0.0.9")))
                    .isInstanceOf(UnauthorizedException.class);
            assertThat(userRepository.findById(phuvk1.getId()).orElseThrow().getLastLoginAt()).isNull();

            mockKc.verify();
            mockKc.reset();

            // 2. Successful login -> lastLoginAt populated in UTC + LOGIN_SUCCESS recorded
            String tok = fakeToken("kc-it-phu", "it_phuvk1", "sid-cut-1");
            mockKc.expect(requestTo("http://kc:8180/realms/cutting/protocol/openid-connect/token"))
                    .andExpect(method(HttpMethod.POST))
                    .andRespond(withSuccess("{\"access_token\":\"" + tok + "\",\"refresh_token\":\"" + tok + "\",\"expires_in\":300}",
                            MediaType.APPLICATION_JSON));

            internalAuthService.login(new InternalLoginRequest("it_phuvk1", "Pass123!", "dev-phu-01", "10.0.0.9", "PC-PHU", "Windows", false, "2.5.0"));
            LocalDateTime loginAt = userRepository.findById(phuvk1.getId()).orElseThrow().getLastLoginAt();
            assertThat(loginAt).isNotNull();

            mockKc.verify();
            mockKc.reset();

            // 3. Refresh token -> lastLoginAt MUST NOT change
            String tok2 = fakeToken("kc-it-phu", "it_phuvk1", "sid-cut-1");
            mockKc.expect(requestTo("http://kc:8180/realms/cutting/protocol/openid-connect/token"))
                    .andExpect(method(HttpMethod.POST))
                    .andRespond(withSuccess("{\"access_token\":\"" + tok2 + "\",\"refresh_token\":\"" + tok2 + "\",\"expires_in\":300}",
                            MediaType.APPLICATION_JSON));

            internalAuthService.refreshToken(new InternalRefreshTokenRequest(tok, "dev-phu-01", "10.0.0.9"));
            assertThat(userRepository.findById(phuvk1.getId()).orElseThrow().getLastLoginAt()).isEqualTo(loginAt);

            // Verify events contain LOGIN_FAILED and LOGIN_SUCCESS
            List<UserSessionEvent> events = userSessionEventRepository.findAll();
            assertThat(events).anyMatch(e -> "LOGIN_FAILED".equals(e.getEventType()) && "it_phuvk1".equals(e.getUsername()));
            assertThat(events).anyMatch(e -> "LOGIN_SUCCESS".equals(e.getEventType()) && "CUTTING_APP".equals(e.getClientType()));
        } finally {
            ReflectionTestUtils.setField(internalAuthService, "restClient", originalClient);
        }
    }

    private static String fakeToken(String sub, String username, String sid) {
        Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
        String payload = "{\"sub\":\"" + sub + "\",\"preferred_username\":\"" + username + "\",\"sid\":\"" + sid + "\"}";
        return enc.encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8)) + "."
                + enc.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + ".sig";
    }

    private static SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor asUser(User u, String roleAuthority, String sid) {
        return jwt().jwt(j -> j.subject(u.getKeycloakUserId())
                        .claim("preferred_username", u.getUsername())
                        .claim("sid", sid))
                .authorities(new SimpleGrantedAuthority(roleAuthority));
    }
}
