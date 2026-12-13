package com.example.svgmanager.integration;

import com.example.svgmanager.dto.request.RecordCutRequest;
import com.example.svgmanager.entity.*;
import com.example.svgmanager.exception.ErrorCodes;
import com.example.svgmanager.repository.*;
import com.example.svgmanager.service.CutHistoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CutHistoryV2IntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DealerRepository dealerRepository;

    @Autowired
    private DealerCutQuotaRepository dealerCutQuotaRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserDeviceRepository userDeviceRepository;

    @Autowired
    private CutJobRepository cutJobRepository;

    @Autowired
    private CutQuotaLedgerRepository cutQuotaLedgerRepository;

    @Autowired
    private CutHistoryService cutHistoryService;

    private Dealer dealerA;
    private Dealer dealerB;
    private User adminUser;
    private User agentA;
    private User unlinkedAgent;
    private User workerA1;
    private User workerA2;
    private User workerB1;
    private UserDevice deviceA1;
    private UserDevice deviceB1;
    private CutJob jobA1;
    private CutJob jobA2;
    private CutJob jobB1;

    @BeforeEach
    void setUp() {
        cutQuotaLedgerRepository.deleteAll();
        cutJobRepository.deleteAll();
        dealerCutQuotaRepository.deleteAll();
        userDeviceRepository.deleteAll();

        long suffix = System.nanoTime();

        dealerA = dealerRepository.save(Dealer.builder()
                .code("DL-A-" + suffix)
                .name("Đại lý A")
                .status("ACTIVE")
                .build());
        dealerB = dealerRepository.save(Dealer.builder()
                .code("DL-B-" + suffix)
                .name("Đại lý B")
                .status("ACTIVE")
                .build());

        dealerCutQuotaRepository.save(new DealerCutQuota(dealerA, 50));
        dealerCutQuotaRepository.save(new DealerCutQuota(dealerB, 50));

        adminUser = userRepository.save(User.builder()
                .username("admin_ch_" + suffix)
                .email("admin_ch_" + suffix + "@test.local")
                .keycloakUserId("kc-admin-ch-" + suffix)
                .role(Role.ADMIN)
                .enabled(true)
                .build());

        agentA = userRepository.save(User.builder()
                .username("agent_a_ch_" + suffix)
                .email("agent_a_ch_" + suffix + "@test.local")
                .keycloakUserId("kc-agent-a-ch-" + suffix)
                .role(Role.AGENT)
                .dealer(dealerA)
                .enabled(true)
                .build());

        unlinkedAgent = userRepository.save(User.builder()
                .username("agent_unlinked_ch_" + suffix)
                .email("agent_unlinked_ch_" + suffix + "@test.local")
                .keycloakUserId("kc-agent-unlinked-ch-" + suffix)
                .role(Role.AGENT)
                .enabled(true)
                .build());

        workerA1 = userRepository.save(User.builder()
                .username("tho_a1_" + suffix)
                .email("tho_a1_" + suffix + "@test.local")
                .keycloakUserId("kc-tho-a1-" + suffix)
                .role(Role.USER)
                .dealer(dealerA)
                .agent(agentA)
                .enabled(true)
                .build());

        workerA2 = userRepository.save(User.builder()
                .username("tho_a2_" + suffix)
                .email("tho_a2_" + suffix + "@test.local")
                .keycloakUserId("kc-tho-a2-" + suffix)
                .role(Role.USER)
                .dealer(dealerA)
                .agent(agentA)
                .enabled(true)
                .build());

        workerB1 = userRepository.save(User.builder()
                .username("tho_b1_" + suffix)
                .email("tho_b1_" + suffix + "@test.local")
                .keycloakUserId("kc-tho-b1-" + suffix)
                .role(Role.USER)
                .dealer(dealerB)
                .enabled(true)
                .build());

        LocalDateTime now = LocalDateTime.now();
        deviceA1 = new UserDevice();
        deviceA1.setUser(workerA1);
        deviceA1.setDeviceId("dev-a1-" + suffix);
        deviceA1.setDeviceName("Máy cắt A1");
        deviceA1.setKeycloakSessionId("sid-a1-" + suffix);
        deviceA1.setStatus(DeviceStatus.ACTIVE);
        deviceA1.setFirstSeenAt(now);
        deviceA1.setLastSeenAt(now);
        deviceA1 = userDeviceRepository.save(deviceA1);

        deviceB1 = new UserDevice();
        deviceB1.setUser(workerB1);
        deviceB1.setDeviceId("dev-b1-" + suffix);
        deviceB1.setDeviceName("Máy cắt B1");
        deviceB1.setKeycloakSessionId("sid-b1-" + suffix);
        deviceB1.setStatus(DeviceStatus.ACTIVE);
        deviceB1.setFirstSeenAt(now);
        deviceB1.setLastSeenAt(now);
        deviceB1 = userDeviceRepository.save(deviceB1);

        jobA1 = new CutJob();
        jobA1.setUserDevice(deviceA1);
        jobA1.setUser(workerA1);
        jobA1.setUsername(workerA1.getUsername());
        jobA1.setDealer(dealerA);
        jobA1.setDealerName(dealerA.getName());
        jobA1.setCutAt(LocalDateTime.of(2026, 8, 15, 16, 40));
        jobA1.setVehicleLabel("Mercedes C300");
        jobA1.setPartLabel("Cản sau");
        jobA1.setFilmUsage("2,2 m");
        jobA1.setFilmUsageMeters(new BigDecimal("2.200"));
        jobA1.setDuration("5′ 47″");
        jobA1.setOutcome(CutOutcome.COMPLETED);
        jobA1.setStatus("SUCCESS");
        jobA1.setCutsConsumed(1);
        jobA1.setBalanceBefore(50);
        jobA1.setBalanceAfter(49);
        jobA1.setRequestId("req-a1");
        jobA1 = cutJobRepository.save(jobA1);

        jobA2 = new CutJob();
        jobA2.setUserDevice(deviceA1);
        jobA2.setUser(workerA2);
        jobA2.setUsername(workerA2.getUsername());
        jobA2.setDealer(dealerA);
        jobA2.setDealerName(dealerA.getName());
        jobA2.setCutAt(LocalDateTime.of(2026, 8, 15, 17, 58));
        jobA2.setVehicleLabel("Kia Sorento");
        jobA2.setPartLabel("Đèn hậu");
        jobA2.setFilmUsage("0,9 m");
        jobA2.setFilmUsageMeters(new BigDecimal("0.900"));
        jobA2.setDuration("2′ 18″");
        jobA2.setOutcome(CutOutcome.RECUT);
        jobA2.setStatus("SUCCESS");
        jobA2.setCutsConsumed(1);
        jobA2.setBalanceBefore(49);
        jobA2.setBalanceAfter(48);
        jobA2.setRequestId("req-a2");
        jobA2 = cutJobRepository.save(jobA2);

        jobB1 = new CutJob();
        jobB1.setUserDevice(deviceB1);
        jobB1.setUser(workerB1);
        jobB1.setUsername(workerB1.getUsername());
        jobB1.setDealer(dealerB);
        jobB1.setDealerName(dealerB.getName());
        jobB1.setCutAt(LocalDateTime.of(2026, 8, 13, 16, 51));
        jobB1.setVehicleLabel("Honda CR-V");
        jobB1.setPartLabel("Trụ B");
        jobB1.setFilmUsage("1,2 m");
        jobB1.setFilmUsageMeters(new BigDecimal("1.200"));
        jobB1.setDuration("3′ 08″");
        jobB1.setOutcome(CutOutcome.MISALIGNED);
        jobB1.setStatus("SUCCESS");
        jobB1.setCutsConsumed(1);
        jobB1.setBalanceBefore(50);
        jobB1.setBalanceAfter(49);
        jobB1.setRequestId("req-b1");
        jobB1 = cutJobRepository.save(jobB1);
    }

    @Test
    @DisplayName("ADMIN views global cut history, filters by dealer/outcome/keyword, and verifies F-38 no-geometry contract")
    void adminGlobalCutHistoryAndFilters() throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v2/cut-history")
                        .with(jwt().jwt(j -> j.subject(adminUser.getKeycloakUserId()))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(3)))
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.content[0].vehicleLabel", is("Kia Sorento")))
                .andExpect(jsonPath("$.content[0].outcome", is("RECUT")))
                .andReturn();

        // F-38: no geometry payload fields in response
        String body = res.getResponse().getContentAsString();
        assertThat(body).doesNotContain("\"svg\"", "\"pathData\"", "\"geometry\"", "\"rawSvg\"");

        // Filter by dealer B and outcome MISALIGNED
        mockMvc.perform(get("/api/v2/cut-history")
                        .param("dealerId", dealerB.getId().toString())
                        .param("outcome", "MISALIGNED")
                        .with(jwt().jwt(j -> j.subject(adminUser.getKeycloakUserId()))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.content[0].vehicleLabel", is("Honda CR-V")));

        // Stats endpoint across system
        mockMvc.perform(get("/api/v2/cut-history/stats")
                        .with(jwt().jwt(j -> j.subject(adminUser.getKeycloakUserId()))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalJobs", is(3)))
                .andExpect(jsonPath("$.completedJobs", is(1)))
                .andExpect(jsonPath("$.recutJobs", is(1)))
                .andExpect(jsonPath("$.misalignedJobs", is(1)))
                .andExpect(jsonPath("$.errorJobs", is(2)))
                .andExpect(jsonPath("$.uniqueVehicles", is(3)))
                .andExpect(jsonPath("$.uniqueWorkers", is(3)))
                .andExpect(jsonPath("$.filmUsedDisplay", is("4,3 m")));
    }

    @Test
    @DisplayName("AGENT is strictly isolated to own dealer on list, stats, detail, and CSV export")
    void agentTenantIsolation() throws Exception {
        // List: only Dealer A's 2 jobs
        mockMvc.perform(get("/api/v2/cut-history")
                        .with(jwt().jwt(j -> j.subject(agentA.getKeycloakUserId()))
                                .authorities(new SimpleGrantedAuthority("ROLE_AGENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(2)))
                .andExpect(jsonPath("$.content[*].dealerId", everyItem(is(dealerA.getId().intValue()))));

        // Stats: only Dealer A
        mockMvc.perform(get("/api/v2/cut-history/stats")
                        .with(jwt().jwt(j -> j.subject(agentA.getKeycloakUserId()))
                                .authorities(new SimpleGrantedAuthority("ROLE_AGENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalJobs", is(2)))
                .andExpect(jsonPath("$.completedJobs", is(1)))
                .andExpect(jsonPath("$.recutJobs", is(1)))
                .andExpect(jsonPath("$.misalignedJobs", is(0)))
                .andExpect(jsonPath("$.filmUsedDisplay", is("3,1 m")));

        // Attempting to filter by Dealer B is rejected with 403
        mockMvc.perform(get("/api/v2/cut-history")
                        .param("dealerId", dealerB.getId().toString())
                        .with(jwt().jwt(j -> j.subject(agentA.getKeycloakUserId()))
                                .authorities(new SimpleGrantedAuthority("ROLE_AGENT"))))
                .andExpect(status().isForbidden());

        // Attempting to fetch Dealer B's cut job detail is rejected with 403
        mockMvc.perform(get("/api/v2/cut-history/{id}", jobB1.getId())
                        .with(jwt().jwt(j -> j.subject(agentA.getKeycloakUserId()))
                                .authorities(new SimpleGrantedAuthority("ROLE_AGENT"))))
                .andExpect(status().isForbidden());

        // CSV Export only includes Dealer A rows
        MvcResult exportRes = mockMvc.perform(get("/api/v2/cut-history/export")
                        .with(jwt().jwt(j -> j.subject(agentA.getKeycloakUserId()))
                                .authorities(new SimpleGrantedAuthority("ROLE_AGENT"))))
                .andExpect(status().isOk())
                .andReturn();

        String csv = new String(exportRes.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(csv).contains("Mercedes C300", "Kia Sorento");
        assertThat(csv).doesNotContain("Honda CR-V");
    }

    @Test
    @DisplayName("Unlinked AGENT receives 403 DEALER_NOT_LINKED and USER role receives 403 FORBIDDEN")
    void unlinkedAgentAndUserForbidden() throws Exception {
        mockMvc.perform(get("/api/v2/cut-history")
                        .with(jwt().jwt(j -> j.subject(unlinkedAgent.getKeycloakUserId()))
                                .authorities(new SimpleGrantedAuthority("ROLE_AGENT"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code", is(ErrorCodes.DEALER_NOT_LINKED)));

        mockMvc.perform(get("/api/v2/cut-history")
                        .with(jwt().jwt(j -> j.subject(workerA1.getKeycloakUserId()))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Recording a cut job via Internal Cutting Service immediately updates V2 Cut History and preserves quota deduction")
    void recordCutAppearsInV2CutHistory() throws Exception {
        Jwt mockDeviceJwt = Jwt.withTokenValue("tok")
                .header("alg", "none")
                .subject(workerA1.getKeycloakUserId())
                .claim("sid", deviceA1.getKeycloakSessionId())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(mockDeviceJwt, List.of(new SimpleGrantedAuthority("ROLE_USER")))
        );

        try {
            RecordCutRequest req = new RecordCutRequest();
            req.setVehicleLabel("VinFast VF 8");
            req.setPartLabel("Nóc xe");
            req.setFilmUsage("3,4 m");
            req.setFilmUsageMeters(new BigDecimal("3.400"));
            req.setDuration("7′ 12″");
            req.setCutAt(LocalDateTime.of(2026, 8, 16, 10, 15));

            cutHistoryService.recordCut(req, "idem-vf8-" + System.nanoTime());
        } finally {
            SecurityContextHolder.clearContext();
        }

        // Verify Dealer A quota decreased from 50 -> 49 and V2 Cut History reflects new job
        DealerCutQuota updatedQuota = dealerCutQuotaRepository.findByDealerId(dealerA.getId()).orElseThrow();
        assertThat(updatedQuota.getRemainingCuts()).isEqualTo(49);

        mockMvc.perform(get("/api/v2/cut-history")
                        .param("q", "VinFast VF 8")
                        .with(jwt().jwt(j -> j.subject(agentA.getKeycloakUserId()))
                                .authorities(new SimpleGrantedAuthority("ROLE_AGENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", is(1)))
                .andExpect(jsonPath("$.content[0].vehicleLabel", is("VinFast VF 8")))
                .andExpect(jsonPath("$.content[0].partLabel", is("Nóc xe")))
                .andExpect(jsonPath("$.content[0].balanceBefore", is(50)))
                .andExpect(jsonPath("$.content[0].balanceAfter", is(49)));
    }
}
