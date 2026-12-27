package com.example.svgmanager.integration;

import com.example.svgmanager.entity.Dealer;
import com.example.svgmanager.entity.Role;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.exception.ErrorCodes;
import com.example.svgmanager.repository.DealerRepository;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.service.InternalAuthService;
import com.example.svgmanager.service.KeycloakUserService;
import com.example.svgmanager.service.impl.InternalAuthServiceImpl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.client.ExpectedCount.manyTimes;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("Account Support Flag End-to-End Integration Tests")
class AccountSupportIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DealerRepository dealerRepository;

    @Autowired
    private InternalAuthService internalAuthService;

    @MockBean
    private KeycloakUserService keycloakUserService;

    private User adminUser;
    private User agentA;
    private User agentB;
    private User regularUserA;
    private User supportUserA;
    private Dealer dealerA;
    private Dealer dealerB;

    @BeforeEach
    void setUp() {
        when(keycloakUserService.createUser(anyString(), anyString(), anyString(), any(Role.class), anyBoolean(), any()))
                .thenAnswer(inv -> "kc-" + UUID.randomUUID());

        adminUser = userRepository.save(User.builder()
                .username("as_admin")
                .email("as_admin@pcut.vn")
                .role(Role.ADMIN)
                .keycloakUserId("kc-as-admin")
                .enabled(true)
                .accountSupport(false)
                .build());

        dealerA = dealerRepository.save(Dealer.builder()
                .code("DL-AS-A")
                .name("Dealer Support A")
                .status("ACTIVE")
                .packageStatus("ACTIVE")
                .packageExpiryDate(LocalDate.now().plusYears(1))
                .maxAccounts(10)
                .totalAllocatedDays(3600)
                .usedAllocatedDays(0)
                .deleted(false)
                .build());

        dealerB = dealerRepository.save(Dealer.builder()
                .code("DL-AS-B")
                .name("Dealer Support B")
                .status("ACTIVE")
                .packageStatus("ACTIVE")
                .packageExpiryDate(LocalDate.now().plusYears(1))
                .maxAccounts(10)
                .totalAllocatedDays(3600)
                .usedAllocatedDays(0)
                .deleted(false)
                .build());

        agentA = userRepository.save(User.builder()
                .username("as_agent_a")
                .email("as_agent_a@pcut.vn")
                .role(Role.AGENT)
                .dealer(dealerA)
                .keycloakUserId("kc-as-agent-a")
                .enabled(true)
                .accountSupport(false)
                .build());
        dealerA.setAgentUser(agentA);
        dealerRepository.save(dealerA);

        agentB = userRepository.save(User.builder()
                .username("as_agent_b")
                .email("as_agent_b@pcut.vn")
                .role(Role.AGENT)
                .dealer(dealerB)
                .keycloakUserId("kc-as-agent-b")
                .enabled(true)
                .accountSupport(true)
                .build());
        dealerB.setAgentUser(agentB);
        dealerRepository.save(dealerB);

        regularUserA = userRepository.save(User.builder()
                .username("as_regular_a")
                .email("as_regular_a@pcut.vn")
                .role(Role.USER)
                .dealer(dealerA)
                .agent(agentA)
                .keycloakUserId("kc-as-regular-a")
                .enabled(true)
                .allocatedDays(360)
                .expirationDate(LocalDate.now().plusDays(360))
                .accountSupport(false)
                .build());

        supportUserA = userRepository.save(User.builder()
                .username("as_support_a")
                .email("as_support_a@pcut.vn")
                .role(Role.USER)
                .dealer(dealerA)
                .agent(agentA)
                .keycloakUserId("kc-as-support-a")
                .enabled(true)
                .allocatedDays(360)
                .expirationDate(LocalDate.now().plusDays(360))
                .accountSupport(true)
                .build());
    }

    private static String jwtWithSid(String username, String sub) {
        Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
        String payload = "{\"sub\":\"" + sub + "\",\"preferred_username\":\"" + username + "\",\"sid\":\"sid-test\"}";
        return enc.encodeToString("{}".getBytes(StandardCharsets.UTF_8)) + "."
                + enc.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + ".sig";
    }

    private static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor jwtFor(User u) {
        return jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()))
                .jwt(j -> j.subject(u.getKeycloakUserId()).claim("preferred_username", u.getUsername()));
    }

    @Test
    @DisplayName("Full flow: ADMIN creates support user -> DB=true -> Internal Login & Profile=true -> ADMIN disables -> immediately false")
    void fullFlow_AdminCreateAndToggle_SyncsDbAdminV2AndInternalApis() throws Exception {
        String createPayload = """
                {
                  "username": "support_flow_01",
                  "email": "support_flow_01@pcut.vn",
                  "fullName": "Support Flow 01",
                  "password": "user2026",
                  "role": "USER",
                  "dealerId": %d,
                  "accountSupport": true,
                  "enabled": true
                }
                """.formatted(dealerA.getId());

        MvcResult createdRes = mockMvc.perform(post("/api/users")
                        .with(jwtFor(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountSupport").value(true))
                .andReturn();

        Long createdId = objectMapper.readTree(createdRes.getResponse().getContentAsString()).path("id").asLong();
        User saved = userRepository.findById(createdId).orElseThrow();
        assertThat(saved.isAccountSupport()).isTrue();

        // API V2 User Detail
        mockMvc.perform(get("/api/users/" + createdId)
                        .with(jwtFor(adminUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountSupport").value(true));

        // Mock Keycloak token endpoint for Internal Login + Refresh
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer mockKc = MockRestServiceServer.bindTo(builder).build();
        Object originalRestClient = ReflectionTestUtils.getField(internalAuthService, "restClient");
        try {
            ReflectionTestUtils.setField(internalAuthService, "restClient", builder.build());
            String kcJwt = jwtWithSid("support_flow_01", saved.getKeycloakUserId());
            mockKc.expect(manyTimes(), requestTo("http://localhost:8180/realms/cutting/protocol/openid-connect/token"))
                    .andExpect(method(HttpMethod.POST))
                    .andRespond(withSuccess("{\"access_token\":\"" + kcJwt + "\",\"refresh_token\":\"" + kcJwt + "\",\"expires_in\":3600,\"token_type\":\"Bearer\"}", MediaType.APPLICATION_JSON));

            // Internal Login API returns accountSupport = true
            mockMvc.perform(post("/api/internal/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "username": "support_flow_01",
                                      "password": "user2026",
                                      "device": "dev-flow-01"
                                    }
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.accessToken").isNotEmpty())
                    .andExpect(jsonPath("$.user.username").value("support_flow_01"))
                    .andExpect(jsonPath("$.user.accountSupport").value(true));

            // Internal User Profile API returns accountSupport = true
            mockMvc.perform(get("/api/v1/profile")
                            .with(jwtFor(saved)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.user.accountSupport").value(true));

            // ADMIN disables accountSupport -> DB false -> Internal Profile & Refresh immediately false
            mockMvc.perform(put("/api/users/" + createdId)
                            .with(jwtFor(adminUser))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "email": "support_flow_01@pcut.vn",
                                      "role": "USER",
                                      "dealerId": %d,
                                      "enabled": true,
                                      "accountSupport": false
                                    }
                                    """.formatted(dealerA.getId())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.accountSupport").value(false));

            assertThat(userRepository.findById(createdId).orElseThrow().isAccountSupport()).isFalse();

            mockMvc.perform(get("/api/v1/profile")
                            .with(jwtFor(saved)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.user.accountSupport").value(false));

            mockMvc.perform(post("/api/internal/auth/refresh")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "refreshToken": "%s",
                                      "device": "dev-flow-01"
                                    }
                                    """.formatted(kcJwt)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.user.accountSupport").value(false));
        } finally {
            ReflectionTestUtils.setField(internalAuthService, "restClient", originalRestClient);
        }
    }

    @Test
    @DisplayName("RBAC & Security: AGENT and USER cannot set/modify/filter accountSupport; support flag grants zero extra admin rights")
    void rbac_AgentAndUserBlocked_AndNoPrivilegeEscalation() throws Exception {
        // AGENT trying to create support user -> 403
        mockMvc.perform(post("/api/users")
                        .with(jwtFor(agentA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "agent_cheat_sup",
                                  "email": "agent_cheat_sup@pcut.vn",
                                  "password": "user2026",
                                  "role": "USER",
                                  "accountSupport": true
                                }
                                """))
                .andExpect(status().isForbidden());

        // AGENT trying to update regularUserA -> 403
        mockMvc.perform(put("/api/users/" + regularUserA.getId())
                        .with(jwtFor(agentA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "as_regular_a@pcut.vn",
                                  "accountSupport": true
                                }
                                """))
                .andExpect(status().isForbidden());

        // AGENT trying to filter by accountSupport -> 403
        mockMvc.perform(get("/api/users?accountSupport=true")
                        .with(jwtFor(agentA)))
                .andExpect(status().isForbidden());

        // USER with accountSupport=true still blocked from /api/users (no privilege escalation)
        mockMvc.perform(get("/api/users")
                        .with(jwtFor(supportUserA)))
                .andExpect(status().isForbidden());

        // Explicit null & wrong type -> 400
        mockMvc.perform(put("/api/users/" + regularUserA.getId())
                        .with(jwtFor(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "as_regular_a@pcut.vn",
                                  "accountSupport": null
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.INVALID_ACCOUNT_SUPPORT));

        mockMvc.perform(post("/api/users")
                        .with(jwtFor(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "bad_type_sup",
                                  "email": "bad_type_sup@pcut.vn",
                                  "password": "user2026",
                                  "role": "USER",
                                  "dealerId": %d,
                                  "accountSupport": "yes"
                                }
                                """.formatted(dealerA.getId())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Filter by accountSupport & Tenant Isolation: accurate totalElements and ADMIN always false")
    void filterAndTenantIsolation_AccurateCounts() throws Exception {
        // Filter accountSupport=true -> as_agent_b and as_support_a (+ any others true)
        MvcResult supportListRes = mockMvc.perform(get("/api/users?accountSupport=true&username=as_")
                        .with(jwtFor(adminUser)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode supJson = objectMapper.readTree(supportListRes.getResponse().getContentAsString());
        assertThat(supJson.path("totalElements").asInt()).isEqualTo(2);
        supJson.path("content").forEach(node -> assertThat(node.path("accountSupport").asBoolean()).isTrue());

        // Filter accountSupport=false -> as_admin, as_agent_a, as_regular_a
        MvcResult regularListRes = mockMvc.perform(get("/api/users?accountSupport=false&username=as_")
                        .with(jwtFor(adminUser)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode regJson = objectMapper.readTree(regularListRes.getResponse().getContentAsString());
        assertThat(regJson.path("totalElements").asInt()).isEqualTo(3);
        regJson.path("content").forEach(node -> assertThat(node.path("accountSupport").asBoolean()).isFalse());

        // AGENT tenant isolation: agentA only sees dealerA users, never dealerB (agentB)
        MvcResult agentAListRes = mockMvc.perform(get("/api/users?username=as_")
                        .with(jwtFor(agentA)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode agentAJson = objectMapper.readTree(agentAListRes.getResponse().getContentAsString());
        assertThat(agentAJson.path("content").toString()).doesNotContain("as_agent_b");
        assertThat(agentAJson.path("content").toString()).contains("as_support_a");
    }

    @Test
    @DisplayName("PATCH /api/v2/users/{userId}/account-support: inline toggle for USER & AGENT, preserves fields, enforces ADMIN-only & syncs Internal API")
    void inlinePatchV2_ToggleSyncsInternalAndEnforcesRbac() throws Exception {
        // 1. ADMIN toggles USER (regularUserA) -> true
        mockMvc.perform(patch("/api/v2/users/" + regularUserA.getId() + "/account-support")
                        .with(jwtFor(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountSupport\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(regularUserA.getId()))
                .andExpect(jsonPath("$.accountSupport").value(true));

        User updatedRegular = userRepository.findById(regularUserA.getId()).orElseThrow();
        assertThat(updatedRegular.isAccountSupport()).isTrue();
        // Other fields untouched
        assertThat(updatedRegular.getEmail()).isEqualTo("as_regular_a@pcut.vn");
        assertThat(updatedRegular.getRole()).isEqualTo(Role.USER);
        assertThat(updatedRegular.getAllocatedDays()).isEqualTo(360);
        assertThat(updatedRegular.getDealer().getId()).isEqualTo(dealerA.getId());

        // Profile API immediately returns true
        mockMvc.perform(get("/api/v1/profile").with(jwtFor(updatedRegular)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.accountSupport").value(true));

        // 2. ADMIN toggles USER back -> false
        mockMvc.perform(patch("/api/v2/users/" + regularUserA.getId() + "/account-support")
                        .with(jwtFor(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountSupport\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountSupport").value(false));

        assertThat(userRepository.findById(regularUserA.getId()).orElseThrow().isAccountSupport()).isFalse();
        mockMvc.perform(get("/api/v1/profile").with(jwtFor(updatedRegular)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.accountSupport").value(false));

        // 3. ADMIN toggles AGENT (agentA) -> true
        mockMvc.perform(patch("/api/v2/users/" + agentA.getId() + "/account-support")
                        .with(jwtFor(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountSupport\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(agentA.getId()))
                .andExpect(jsonPath("$.accountSupport").value(true));

        // 4. Reject marking ADMIN -> 400
        mockMvc.perform(patch("/api/v2/users/" + adminUser.getId() + "/account-support")
                        .with(jwtFor(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountSupport\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.ADMIN_ACCOUNT_SUPPORT_NOT_ALLOWED));

        // 5. Reject AGENT & USER callers -> 403
        mockMvc.perform(patch("/api/v2/users/" + regularUserA.getId() + "/account-support")
                        .with(jwtFor(agentA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountSupport\":true}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v2/users/" + regularUserA.getId() + "/account-support")
                        .with(jwtFor(regularUserA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountSupport\":true}"))
                .andExpect(status().isForbidden());

        // 6. Reject non-boolean / null / empty body -> 400
        mockMvc.perform(patch("/api/v2/users/" + regularUserA.getId() + "/account-support")
                        .with(jwtFor(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountSupport\":\"yes\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.INVALID_ACCOUNT_SUPPORT));

        mockMvc.perform(patch("/api/v2/users/" + regularUserA.getId() + "/account-support")
                        .with(jwtFor(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountSupport\":null}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/api/v2/users/" + regularUserA.getId() + "/account-support")
                        .with(jwtFor(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }
}
