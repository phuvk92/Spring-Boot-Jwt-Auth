package com.example.svgmanager.integration;

import com.example.svgmanager.entity.Dealer;
import com.example.svgmanager.entity.Role;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.exception.ErrorCodes;
import com.example.svgmanager.repository.DealerRepository;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.service.KeycloakUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("Role-Based Password Policy Integration Tests")
class RoleBasedPasswordPolicyIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DealerRepository dealerRepository;

    @MockBean
    private KeycloakUserService keycloakUserService;

    private User adminOperator;
    private User agentOperator;
    private User targetWorker;
    private Dealer dealerA;
    private Dealer dealerB;

    @BeforeEach
    void setUp() {
        when(keycloakUserService.createUser(anyString(), anyString(), anyString(), any(Role.class), anyBoolean(), any()))
                .thenAnswer(inv -> "kc-" + UUID.randomUUID());

        adminOperator = userRepository.save(User.builder()
                .username("rbp_admin")
                .email("rbp_admin@pcut.vn")
                .role(Role.ADMIN)
                .keycloakUserId("kc-rbp-admin")
                .enabled(true)
                .build());

        dealerA = dealerRepository.save(Dealer.builder()
                .code("DL-RBP-A")
                .name("Dealer RBP A")
                .status("ACTIVE")
                .packageStatus("ACTIVE")
                .packageExpiryDate(LocalDate.now().plusYears(1))
                .maxAccounts(10)
                .totalAllocatedDays(3600)
                .usedAllocatedDays(0)
                .deleted(false)
                .build());

        dealerB = dealerRepository.save(Dealer.builder()
                .code("DL-RBP-B")
                .name("Dealer RBP B")
                .status("ACTIVE")
                .packageStatus("ACTIVE")
                .packageExpiryDate(LocalDate.now().plusYears(1))
                .maxAccounts(10)
                .totalAllocatedDays(3600)
                .usedAllocatedDays(0)
                .deleted(false)
                .build());

        agentOperator = userRepository.save(User.builder()
                .username("rbp_agent")
                .email("rbp_agent@pcut.vn")
                .role(Role.AGENT)
                .dealer(dealerA)
                .keycloakUserId("kc-rbp-agent")
                .enabled(true)
                .build());
        dealerA.setAgentUser(agentOperator);
        dealerRepository.save(dealerA);

        targetWorker = userRepository.save(User.builder()
                .username("rbp_worker_1")
                .email("rbp_worker_1@pcut.vn")
                .role(Role.USER)
                .dealer(dealerA)
                .agent(agentOperator)
                .keycloakUserId("kc-rbp-worker-1")
                .enabled(true)
                .allocatedDays(360)
                .expirationDate(LocalDate.now().plusDays(360))
                .build());
    }

    @Test
    @DisplayName("1. ADMIN creates USER with simple >=8 char password (letters-only / digits-only) -> 201 Created without mutation")
    void adminCreateUser_SimplifiedPassword_Succeeds() throws Exception {
        String payload = """
                {
                  "username": "simple_user_1",
                  "email": "simple_user_1@pcut.vn",
                  "password": "   xuongfilm   ",
                  "role": "USER",
                  "dealerId": %d,
                  "enabled": true
                }
                """.formatted(dealerA.getId());

        mockMvc.perform(post("/api/users")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")).jwt(j -> j.claim("preferred_username", "rbp_admin")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("simple_user_1"));

        ArgumentCaptor<String> passCaptor = ArgumentCaptor.forClass(String.class);
        verify(keycloakUserService).createUser(eq("simple_user_1"), eq("simple_user_1@pcut.vn"), passCaptor.capture(), eq(Role.USER), eq(true), any());
        assertThat(passCaptor.getValue()).isEqualTo("xuongfilm");
    }

    @Test
    @DisplayName("2. ADMIN creates AGENT and Dealer with simple digits-only password -> 201 Created")
    void adminCreateAgentAndDealer_SimplifiedPassword_Succeeds() throws Exception {
        String userPayload = """
                {
                  "username": "simple_agent_1",
                  "email": "simple_agent_1@pcut.vn",
                  "password": "09051234",
                  "role": "AGENT",
                  "dealerId": %d,
                  "enabled": true
                }
                """.formatted(dealerB.getId());

        mockMvc.perform(post("/api/users")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")).jwt(j -> j.claim("preferred_username", "rbp_admin")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("AGENT"));

        String dealerPayload = """
                {
                  "code": "DL-SIMPLE-AGENT",
                  "name": "Dealer Simple Pass",
                  "status": "ACTIVE",
                  "maxAccounts": 5,
                  "totalAllocatedDays": 360,
                  "packageStatus": "ACTIVE",
                  "agentUsername": "agent_simple_2",
                  "agentEmail": "agent_simple_2@pcut.vn",
                  "agentPassword": "danang2026"
                }
                """;

        mockMvc.perform(post("/api/dealers")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")).jwt(j -> j.claim("preferred_username", "rbp_admin")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(dealerPayload))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("3. AGENT creates USER with simple password -> 201 Created; AGENT cannot create ADMIN")
    void agentCreateUser_SimplifiedPassword_AndBlocksAdminCreation() throws Exception {
        String payload = """
                {
                  "username": "tho_simple_02",
                  "email": "tho_simple_02@pcut.vn",
                  "password": "minhhoang",
                  "role": "USER",
                  "allocatedDays": 180,
                  "enabled": true
                }
                """;

        mockMvc.perform(post("/api/users")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_AGENT")).jwt(j -> j.claim("preferred_username", "rbp_agent")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("USER"));

        String elevatePayload = """
                {
                  "username": "hacker_admin",
                  "email": "hacker@pcut.vn",
                  "password": "AdminPass123!",
                  "role": "ADMIN"
                }
                """;

        mockMvc.perform(post("/api/users")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_AGENT")).jwt(j -> j.claim("preferred_username", "rbp_agent")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(elevatePayload))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("4. ADMIN creation still rejects weak/simple password under strict ADMIN policy")
    void adminCreateAdmin_RejectsWeakPassword() throws Exception {
        String payload = """
                {
                  "username": "new_admin_weak",
                  "email": "new_admin_weak@pcut.vn",
                  "password": "pcut2026",
                  "role": "ADMIN",
                  "enabled": true
                }
                """;

        mockMvc.perform(post("/api/users")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")).jwt(j -> j.claim("preferred_username", "rbp_admin")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.PASSWORD_ADMIN_POLICY_VIOLATION))
                .andExpect(jsonPath("$.field").value("password"));

        verify(keycloakUserService, never()).createUser(eq("new_admin_weak"), anyString(), anyString(), any(), anyBoolean(), any());
    }

    @Test
    @DisplayName("5. USER & AGENT reject <8 chars, common/leaked, and username-matching passwords")
    void userResetAndCreate_RejectsTooShortCommonAndUsernameMatch() throws Exception {
        // Too short (<8)
        mockMvc.perform(post("/api/users/" + targetWorker.getId() + "/reset-password")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_AGENT")).jwt(j -> j.claim("preferred_username", "rbp_agent")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\": \"1234567\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.PASSWORD_TOO_SHORT));

        // Common / leaked
        mockMvc.perform(post("/api/users/" + targetWorker.getId() + "/reset-password")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_AGENT")).jwt(j -> j.claim("preferred_username", "rbp_agent")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\": \"12345678\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.PASSWORD_COMMON_OR_WEAK));

        // Same as username (case-insensitive)
        mockMvc.perform(post("/api/users/" + targetWorker.getId() + "/reset-password")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_AGENT")).jwt(j -> j.claim("preferred_username", "rbp_agent")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\": \"RBP_WORKER_1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.PASSWORD_SAME_AS_USERNAME));

        // Valid simple reset by AGENT for USER
        mockMvc.perform(post("/api/users/" + targetWorker.getId() + "/reset-password")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_AGENT")).jwt(j -> j.claim("preferred_username", "rbp_agent")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\": \"pcut8899\"}"))
                .andExpect(status().isOk());

        verify(keycloakUserService).resetPassword("kc-rbp-worker-1", "pcut8899");
    }

    @Test
    @DisplayName("6. ADMIN reset password for another ADMIN enforces strict ADMIN policy")
    void adminResetAdminPassword_RequiresStrictPolicy() throws Exception {
        mockMvc.perform(post("/api/users/" + adminOperator.getId() + "/reset-password")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")).jwt(j -> j.claim("preferred_username", "rbp_admin")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\": \"simple123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.PASSWORD_ADMIN_POLICY_VIOLATION));

        verify(keycloakUserService, never()).resetPassword(eq("kc-rbp-admin"), eq("simple123"));
    }

    @Test
    @DisplayName("7. Promoting USER -> ADMIN requires new ADMIN-compliant password and revokes sessions")
    void promoteUserToAdmin_RequiresStrictPasswordAndRevokesSessions() throws Exception {
        // Without newPassword -> rejected
        mockMvc.perform(patch("/api/users/" + targetWorker.getId() + "/role")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")).jwt(j -> j.claim("preferred_username", "rbp_admin")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"ADMIN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.PASSWORD_REQUIRED_ON_ADMIN_UPGRADE));

        // Weak password -> rejected
        mockMvc.perform(patch("/api/users/" + targetWorker.getId() + "/role")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")).jwt(j -> j.claim("preferred_username", "rbp_admin")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"ADMIN\", \"newPassword\": \"xuongfilm\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.PASSWORD_ADMIN_POLICY_VIOLATION));

        // PUT /api/users/{id} upgrade to ADMIN without password -> rejected
        mockMvc.perform(put("/api/users/" + targetWorker.getId())
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")).jwt(j -> j.claim("preferred_username", "rbp_admin")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "rbp_worker_1@pcut.vn",
                                  "role": "ADMIN",
                                  "enabled": true
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCodes.PASSWORD_REQUIRED_ON_ADMIN_UPGRADE));

        // Confirm DB role stayed USER
        User stillWorker = userRepository.findById(targetWorker.getId()).orElseThrow();
        assertThat(stillWorker.getRole()).isEqualTo(Role.USER);

        // Valid ADMIN-compliant password -> promoted + password reset + sessions logged out
        mockMvc.perform(patch("/api/users/" + targetWorker.getId() + "/role")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")).jwt(j -> j.claim("preferred_username", "rbp_admin")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\": \"ADMIN\", \"newPassword\": \"AdminStrong123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        verify(keycloakUserService).resetPassword("kc-rbp-worker-1", "AdminStrong123!");
        verify(keycloakUserService).updateRole("kc-rbp-worker-1", Role.USER, Role.ADMIN);
        verify(keycloakUserService).logoutUserSessions("kc-rbp-worker-1");
    }
}
