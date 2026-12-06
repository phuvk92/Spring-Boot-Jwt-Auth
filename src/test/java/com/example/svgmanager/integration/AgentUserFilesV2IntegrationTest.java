package com.example.svgmanager.integration;

import com.example.svgmanager.entity.Dealer;
import com.example.svgmanager.entity.Role;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.repository.DealerRepository;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.service.internal.v2.InternalUserFileV2Service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AgentUserFilesV2IntegrationTest {

    private static final String SAMPLE_SVG =
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?><svg xmlns=\"http://www.w3.org/2000/svg\" width=\"500\" height=\"400\"><rect x=\"10\" y=\"10\" width=\"100\" height=\"50\" fill=\"#10B981\"/></svg>";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DealerRepository dealerRepository;

    @Autowired
    private InternalUserFileV2Service userFileV2Service;

    private Dealer dealerA;
    private Dealer dealerB;
    private User adminUser;
    private User agentA;
    private User agentB;
    private User agentNoDealer;
    private User userA;
    private User userB;
    private Long fileAId;
    private Long fileBId;

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor asJwt(User user, String role) {
        return jwt().jwt(j -> j.subject(user.getKeycloakUserId()).claim("preferred_username", user.getUsername()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        dealerA = dealerRepository.save(Dealer.builder().code("DLR_V2_A_" + suffix).name("Dealer V2 A").build());
        dealerB = dealerRepository.save(Dealer.builder().code("DLR_V2_B_" + suffix).name("Dealer V2 B").build());

        adminUser = userRepository.save(User.builder()
                .username("v2_admin_" + suffix)
                .email("v2_admin_" + suffix + "@example.com")
                .keycloakUserId("kc-v2-admin-" + suffix)
                .role(Role.ADMIN)
                .enabled(true)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());

        agentA = userRepository.save(User.builder()
                .username("v2_agent_a_" + suffix)
                .email("v2_agent_a_" + suffix + "@example.com")
                .keycloakUserId("kc-v2-agent-a-" + suffix)
                .dealer(dealerA)
                .role(Role.AGENT)
                .enabled(true)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());

        agentB = userRepository.save(User.builder()
                .username("v2_agent_b_" + suffix)
                .email("v2_agent_b_" + suffix + "@example.com")
                .keycloakUserId("kc-v2-agent-b-" + suffix)
                .dealer(dealerB)
                .role(Role.AGENT)
                .enabled(true)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());

        agentNoDealer = userRepository.save(User.builder()
                .username("v2_agent_none_" + suffix)
                .email("v2_agent_none_" + suffix + "@example.com")
                .keycloakUserId("kc-v2-agent-none-" + suffix)
                .dealer(null)
                .role(Role.AGENT)
                .enabled(true)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());

        userA = userRepository.save(User.builder()
                .username("v2_user_a_" + suffix)
                .email("v2_user_a_" + suffix + "@example.com")
                .keycloakUserId("kc-v2-user-a-" + suffix)
                .dealer(dealerA)
                .role(Role.USER)
                .enabled(true)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());

        userB = userRepository.save(User.builder()
                .username("v2_user_b_" + suffix)
                .email("v2_user_b_" + suffix + "@example.com")
                .keycloakUserId("kc-v2-user-b-" + suffix)
                .dealer(dealerB)
                .role(Role.USER)
                .enabled(true)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build());

        fileAId = userFileV2Service.saveUserFile(
                userA,
                SAMPLE_SVG.getBytes(StandardCharsets.UTF_8),
                "dealer_a_sample.svg",
                "image/svg+xml",
                "DealerA_V2_Saved.svg",
                null, null, "Toyota", "Camry", 2022, 2024, null,
                "PPF_BODY", "PPF Thân xe", 1520.0, "MM", 3000.0, "MM",
                3000.0, 1520.0, null, "File V2 đại lý A"
        ).getId();

        fileBId = userFileV2Service.saveUserFile(
                userB,
                SAMPLE_SVG.getBytes(StandardCharsets.UTF_8),
                "dealer_b_sample.svg",
                "image/svg+xml",
                "DealerB_V2_Saved.svg",
                null, null, "Ford", "Ranger", 2023, 2025, null,
                "PPF_BODY", "PPF Thân xe", 1520.0, "MM", 3000.0, "MM",
                3000.0, 1520.0, null, "File V2 đại lý B"
        ).getId();
    }

    @Test
    @DisplayName("Agent V2 List: AGENT chỉ xem được file V2 của user thuộc đại lý mình")
    void agentSeesOnlyOwnDealerV2Files() throws Exception {
        mockMvc.perform(get("/api/agent/v2/user-files")
                        .with(asJwt(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.content[0].id", is(fileAId.intValue())))
                .andExpect(jsonPath("$.content[0].fileName", is("DealerA_V2_Saved.svg")))
                .andExpect(jsonPath("$.content[0].dealer.name", is("Dealer V2 A")));

        mockMvc.perform(get("/api/agent/v2/user-files")
                        .with(asJwt(agentB, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.content[0].id", is(fileBId.intValue())))
                .andExpect(jsonPath("$.content[0].fileName", is("DealerB_V2_Saved.svg")))
                .andExpect(jsonPath("$.content[0].dealer.name", is("Dealer V2 B")));
    }

    @Test
    @DisplayName("Agent V2 List: Lọc theo userId của đại lý khác trả về rỗng; AGENT không gắn đại lý trả về rỗng")
    void agentFilterByForeignUserOrNoDealerReturnsEmpty() throws Exception {
        mockMvc.perform(get("/api/agent/v2/user-files")
                        .param("userId", userB.getId().toString())
                        .with(asJwt(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(0)))
                .andExpect(jsonPath("$.content", hasSize(0)));

        mockMvc.perform(get("/api/agent/v2/user-files")
                        .with(asJwt(agentNoDealer, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(0)))
                .andExpect(jsonPath("$.content", hasSize(0)));
    }

    @Test
    @DisplayName("Agent V2 Detail: AGENT xem được chi tiết file V2 cùng đại lý, bị chặn 403 với file đại lý khác")
    void agentDetailRespectsDealerIsolation() throws Exception {
        mockMvc.perform(get("/api/agent/v2/user-files/" + fileAId)
                        .with(asJwt(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(fileAId.intValue())))
                .andExpect(jsonPath("$.fileName", is("DealerA_V2_Saved.svg")));

        mockMvc.perform(get("/api/agent/v2/user-files/" + fileBId)
                        .with(asJwt(agentA, "AGENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Authorization Check: USER và ADMIN bị chặn 403 khi gọi /api/agent/v2/user-files; AGENT bị chặn 403 khi gọi /api/admin/v2/user-files")
    void roleAuthorizationChecks() throws Exception {
        mockMvc.perform(get("/api/agent/v2/user-files")
                        .with(asJwt(userA, "USER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/agent/v2/user-files")
                        .with(asJwt(adminUser, "ADMIN")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/v2/user-files")
                        .with(asJwt(agentA, "AGENT")))
                .andExpect(status().isForbidden());
    }
}
