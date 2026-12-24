package com.example.svgmanager.integration;

import com.example.svgmanager.dto.request.ResetPasswordRequest;
import com.example.svgmanager.dto.request.UpdateDealerBrandingRequest;
import com.example.svgmanager.entity.*;
import com.example.svgmanager.repository.*;
import com.example.svgmanager.service.KeycloakUserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DealerPortalV2IntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DealerRepository dealerRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserDeviceRepository userDeviceRepository;

    @Autowired
    private CutJobRepository cutJobRepository;

    @Autowired
    private DealerBrandingRepository dealerBrandingRepository;

    @MockBean
    private KeycloakUserService keycloakUserService;

    private Dealer dealerA;
    private Dealer dealerB;
    private User agentA;
    private User agentB;
    private User agentUnlinked;
    private User workerA;
    private User workerB;
    private UserDevice deviceA;

    @BeforeEach
    void setUp() {
        dealerA = dealerRepository.save(Dealer.builder()
                .name("Decal Ô Tô Sài Gòn")
                .code("DL-SG-01")
                .plan("Chuỗi")
                .status("ACTIVE")
                .maxAccounts(20)
                .totalAllocatedDays(3600)
                .usedAllocatedDays(360)
                .packageStartDate(LocalDate.now().minusDays(30))
                .packageExpiryDate(LocalDate.now().plusDays(150))
                .packageStatus("ACTIVE")
                .deleted(false)
                .build());

        dealerB = dealerRepository.save(Dealer.builder()
                .name("Decal Hà Nội")
                .code("DL-HN-02")
                .plan("Cơ bản")
                .status("ACTIVE")
                .maxAccounts(5)
                .totalAllocatedDays(1000)
                .usedAllocatedDays(0)
                .packageStartDate(LocalDate.now().minusDays(10))
                .packageExpiryDate(LocalDate.now().plusDays(60))
                .packageStatus("ACTIVE")
                .deleted(false)
                .build());

        agentA = userRepository.save(User.builder()
                .keycloakUserId("kc-dp-agent-a")
                .username("agent_sg")
                .email("agent_sg@pcut.vn")
                .fullName("Nguyễn Văn Thắng")
                .role(Role.AGENT)
                .dealer(dealerA)
                .enabled(true)
                .deleted(false)
                .build());
        dealerA.setAgentUser(agentA);
        dealerRepository.save(dealerA);

        agentB = userRepository.save(User.builder()
                .keycloakUserId("kc-dp-agent-b")
                .username("agent_hn")
                .email("agent_hn@pcut.vn")
                .fullName("Lê Hoàng")
                .role(Role.AGENT)
                .dealer(dealerB)
                .enabled(true)
                .deleted(false)
                .build());
        dealerB.setAgentUser(agentB);
        dealerRepository.save(dealerB);

        agentUnlinked = userRepository.save(User.builder()
                .keycloakUserId("kc-dp-agent-unlinked")
                .username("agent_unlinked")
                .email("unlinked@pcut.vn")
                .role(Role.AGENT)
                .enabled(true)
                .deleted(false)
                .build());

        workerA = User.builder()
                .keycloakUserId("kc-dp-worker-a")
                .username("tho_sg_01")
                .email("tho_sg_01@pcut.vn")
                .fullName("Trần Minh Hoàng")
                .role(Role.USER)
                .dealer(dealerA)
                .agent(agentA)
                .allocatedDays(360)
                .expirationDate(LocalDate.now().plusDays(180))
                .enabled(true)
                .deleted(false)
                .build();
        workerA.setMaxDevices(2);
        workerA = userRepository.save(workerA);

        workerB = User.builder()
                .keycloakUserId("kc-dp-worker-b")
                .username("tho_hn_01")
                .email("tho_hn_01@pcut.vn")
                .fullName("Phạm Văn B")
                .role(Role.USER)
                .dealer(dealerB)
                .agent(agentB)
                .enabled(true)
                .deleted(false)
                .build();
        workerB.setMaxDevices(2);
        workerB = userRepository.save(workerB);

        deviceA = userDeviceRepository.save(UserDevice.register(
                workerA, "dev-sg-01", "PC Xưởng 1", "Windows", "192.168.1.10", "sess-sg-1", LocalDateTime.now()));

        UserDevice deviceB = userDeviceRepository.save(UserDevice.register(
                workerB, "dev-hn-01", "PC Hà Nội", "Windows", "10.0.0.10", "sess-hn-1", LocalDateTime.now()));

        cutJobRepository.save(buildJob(deviceA, dealerA, workerA, LocalDateTime.now().minusDays(1), "Nắp capo", "VinFast VF 8", CutOutcome.COMPLETED, "d-1"));
        cutJobRepository.save(buildJob(deviceA, dealerA, workerA, LocalDateTime.now(), "Đèn hậu", "Toyota Camry 2.5Q", CutOutcome.RECUT, "d-2"));
        cutJobRepository.save(buildJob(deviceB, dealerB, workerB, LocalDateTime.now().minusDays(1), "Cản trước", "Honda CR-V", CutOutcome.COMPLETED, "d-3"));
    }

    private static CutJob buildJob(
            UserDevice device, Dealer dealer, User worker, LocalDateTime cutAt,
            String partLabel, String vehicleLabel, CutOutcome outcome, String designId
    ) {
        CutJob job = new CutJob();
        job.setUserDevice(device);
        job.setDealer(dealer);
        job.setDealerName(dealer.getName());
        job.setUser(worker);
        job.setUsername(worker.getUsername());
        job.setCutAt(cutAt);
        job.setPartLabel(partLabel);
        job.setVehicleLabel(vehicleLabel);
        job.setFilmUsage("1.0 m");
        job.setDuration("2m");
        job.setOutcome(outcome);
        job.setDesignId(designId);
        job.setDesignVersion(1);
        job.setStatus("SUCCESS");
        job.setCutsConsumed(1);
        return job;
    }

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor jwtFor(User u, String role) {
        return jwt().jwt(b -> b.subject(u.getKeycloakUserId())
                        .claim("preferred_username", u.getUsername())
                        .claim("realm_access", Map.of("roles", List.of(role))))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    @DisplayName("Overview & Reports trả đúng dữ liệu cách ly cho Dealer A, không lẫn Dealer B")
    void overviewAndReports_IsolatedByDealer() throws Exception {
        mockMvc.perform(get("/api/v2/dealer-portal/overview").with(jwtFor(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dealer.code").value("DL-SG-01"))
                .andExpect(jsonPath("$.license.usedAccounts").value(1))
                .andExpect(jsonPath("$.license.maxAccounts").value(20))
                .andExpect(jsonPath("$.license.activatedDevices").value(1))
                .andExpect(jsonPath("$.kpis.yesterdayJobs").value(1))
                .andExpect(jsonPath("$.kpis.todayJobs").value(1))
                .andExpect(jsonPath("$.kpis.totalJobs14Days").value(2))
                .andExpect(jsonPath("$.kpis.errorJobs14Days").value(1))
                .andExpect(jsonPath("$.kpis.errorRatePercent").value(50.0))
                .andExpect(jsonPath("$.dailyOutput", hasSize(14)))
                .andExpect(jsonPath("$.workerStats[0].username").value("tho_sg_01"));

        mockMvc.perform(get("/api/v2/dealer-portal/reports").param("period", "MONTH").with(jwtFor(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalJobs").value(2))
                .andExpect(jsonPath("$.uniqueVehicles").value(2))
                .andExpect(jsonPath("$.errorCauses[0].code").value("RECUT"))
                .andExpect(jsonPath("$.topModels[*].vehicleLabel", not(hasItem("Honda CR-V"))));

        mockMvc.perform(get("/api/v2/dealer-portal/plan").with(jwtFor(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("Chuỗi"))
                .andExpect(jsonPath("$.activatedDevices").value(1));

        mockMvc.perform(get("/api/v2/dealer-portal/library").with(jwtFor(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dealerTemplateCount").value(0));
    }

    @Test
    @DisplayName("AGENT chưa liên kết đại lý bị chặn 403 DEALER_NOT_LINKED")
    void unlinkedAgent_Blocked403() throws Exception {
        mockMvc.perform(get("/api/v2/dealer-portal/overview").with(jwtFor(agentUnlinked, "AGENT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("DEALER_NOT_LINKED"));
    }

    @Test
    @DisplayName("Dealer Branding V2 CRUD & Asset Upload hoạt động và kiểm tra bảng màu hợp lệ")
    void dealerBrandingV2_CrudAndAssets() throws Exception {
        UpdateDealerBrandingRequest req = new UpdateDealerBrandingRequest();
        req.setDisplayName("SG Decal");
        req.setPrimaryColor("#2563C9");
        req.setSecondaryColor("#F0A32A");
        req.setTheme("dark");
        req.setSlogan("Dán phim chuẩn xưởng");
        req.setHotline("0908 214 776");
        req.setReceiptFooter("Decal Ô Tô Sài Gòn · Q.12");
        req.setShowDealerNameNextToLogo(true);
        req.setPrintLogoOnReceipt(true);
        req.setWatermarkPdf(true);
        req.setAllowWorkerThemeToggle(false);

        mockMvc.perform(put("/api/v2/dealers/me/branding")
                        .with(jwtFor(agentA, "AGENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customized").value(true))
                .andExpect(jsonPath("$.displayName").value("SG Decal"))
                .andExpect(jsonPath("$.primaryColor").value("#2563C9"))
                .andExpect(jsonPath("$.printLogoOnReceipt").value(true));

        UpdateDealerBrandingRequest bad = new UpdateDealerBrandingRequest();
        bad.setPrimaryColor("#123456");
        mockMvc.perform(put("/api/v2/dealers/me/branding")
                        .with(jwtFor(agentA, "AGENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bad)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PRIMARY_COLOR"));

        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);
        MockMultipartFile file = new MockMultipartFile("file", "icon.png", "image/png", baos.toByteArray());

        mockMvc.perform(multipart("/api/v2/dealers/me/branding/assets/app-icon")
                        .file(file)
                        .with(jwtFor(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasAppIcon").value(true))
                .andExpect(jsonPath("$.appIconFilename").value("icon.png"));

        mockMvc.perform(get("/api/v2/dealers/me/branding/assets/app-icon").with(jwtFor(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"));

        mockMvc.perform(delete("/api/v2/dealers/me/branding").with(jwtFor(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customized").value(false));
    }

    @Test
    @DisplayName("AGENT được cấp lại mật khẩu cho thợ thuộc đại lý mình, bị chặn khi chạm vào thợ đại lý khác")
    void agentResetPassword_ScopedToOwnDealer() throws Exception {
        ResetPasswordRequest pwdReq = new ResetPasswordRequest();
        pwdReq.setNewPassword("WorkerPass@123");

        mockMvc.perform(post("/api/users/" + workerA.getId() + "/reset-password")
                        .with(jwtFor(agentA, "AGENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pwdReq)))
                .andExpect(status().isOk());

        verify(keycloakUserService).resetPassword("kc-dp-worker-a", "WorkerPass@123");

        mockMvc.perform(post("/api/users/" + workerB.getId() + "/reset-password")
                        .with(jwtFor(agentA, "AGENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pwdReq)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Self Session V2 endpoint trả danh sách thiết bị của tài khoản hiện tại")
    void mySessionDetail_ReturnsOwnDevices() throws Exception {
        mockMvc.perform(get("/api/v2/sessions/me").with(jwtFor(workerA, "USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("tho_sg_01"))
                .andExpect(jsonPath("$.devices[0].deviceName").value("PC Xưởng 1"));
    }

    @Test
    @DisplayName("Workshop Workers V2 chỉ trả tài khoản USER thuộc đại lý, loại bỏ AGENT/ADMIN/đại lý khác và tính summary chính xác trước phân trang")
    void workshopWorkersV2_ExcludesAgentAndIsolatesByDealer() throws Exception {
        // Thêm thêm thợ hết hạn, thợ sắp hết hạn và thợ bị khoá vào dealerA để kiểm thử summary + filter + pagination
        User workerExpiringSoon = userRepository.save(User.builder()
                .keycloakUserId("kc-dp-worker-soon")
                .username("tho_sg_02")
                .email("tho_sg_02@pcut.vn")
                .fullName("Lê Sắp Hết Hạn")
                .role(Role.USER)
                .dealer(dealerA)
                .agent(agentA)
                .allocatedDays(30)
                .expirationDate(LocalDate.now().plusDays(3))
                .enabled(true)
                .deleted(false)
                .build());

        User workerExpired = userRepository.save(User.builder()
                .keycloakUserId("kc-dp-worker-exp")
                .username("tho_sg_03")
                .email("tho_sg_03@pcut.vn")
                .fullName("Phạm Hết Hạn")
                .role(Role.USER)
                .dealer(dealerA)
                .agent(agentA)
                .allocatedDays(30)
                .expirationDate(LocalDate.now().minusDays(2))
                .enabled(true)
                .deleted(false)
                .build());

        User workerLocked = userRepository.save(User.builder()
                .keycloakUserId("kc-dp-worker-locked")
                .username("tho_sg_04")
                .email("tho_sg_04@pcut.vn")
                .fullName("Võ Đã Khoá")
                .role(Role.USER)
                .dealer(dealerA)
                .agent(agentA)
                .allocatedDays(90)
                .expirationDate(LocalDate.now().plusDays(60))
                .enabled(false)
                .deleted(false)
                .build());

        // Gắn thêm một thiết bị ACTIVE giả định trên agentA để kiểm chứng /api/v2/dealer-portal/devices cũng loại AGENT
        userDeviceRepository.save(UserDevice.register(
                agentA, "dev-agent-sg", "Laptop Quản Lý", "macOS", "10.1.1.1", "sess-agent-1", LocalDateTime.now()));

        // 1) Danh sách Thợ của xưởng: 4 USER thuộc dealerA, tuyệt đối không có agent_sg và tho_hn_01
        mockMvc.perform(get("/api/v2/dealer-portal/workers")
                        .param("page", "0")
                        .param("size", "2")
                        .with(jwtFor(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalWorkers").value(4))
                .andExpect(jsonPath("$.summary.activeWorkers").value(2))
                .andExpect(jsonPath("$.summary.expiringSoonWorkers").value(1))
                .andExpect(jsonPath("$.summary.expiredWorkers").value(1))
                .andExpect(jsonPath("$.summary.lockedWorkers").value(1))
                .andExpect(jsonPath("$.workers.totalElements").value(4))
                .andExpect(jsonPath("$.workers.totalPages").value(2))
                .andExpect(jsonPath("$.workers.content", hasSize(2)))
                .andExpect(jsonPath("$.monthlyJobsByUserId").isMap())
                .andExpect(jsonPath("$.workers.content[*].role", everyItem(is("USER"))))
                .andExpect(jsonPath("$.workers.content[*].username", not(hasItem("agent_sg"))))
                .andExpect(jsonPath("$.workers.content[*].username", not(hasItem("tho_hn_01"))));

        // 2) Tìm kiếm theo tên tài khoản AGENT phải trả về 0 bản ghi dù tổng summary vẫn là 4
        mockMvc.perform(get("/api/v2/dealer-portal/workers")
                        .param("search", "agent_sg")
                        .with(jwtFor(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalWorkers").value(4))
                .andExpect(jsonPath("$.workers.totalElements").value(0))
                .andExpect(jsonPath("$.workers.content", hasSize(0)));

        // 3) Lọc trạng thái EXPIRING_SOON, EXPIRED, LOCKED
        mockMvc.perform(get("/api/v2/dealer-portal/workers")
                        .param("status", "EXPIRING_SOON")
                        .with(jwtFor(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workers.totalElements").value(1))
                .andExpect(jsonPath("$.workers.content[0].username").value(workerExpiringSoon.getUsername()));

        mockMvc.perform(get("/api/v2/dealer-portal/workers")
                        .param("status", "EXPIRED")
                        .with(jwtFor(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workers.totalElements").value(1))
                .andExpect(jsonPath("$.workers.content[0].username").value(workerExpired.getUsername()));

        mockMvc.perform(get("/api/v2/dealer-portal/workers")
                        .param("status", "LOCKED")
                        .with(jwtFor(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workers.totalElements").value(1))
                .andExpect(jsonPath("$.workers.content[0].username").value(workerLocked.getUsername()));

        // 4) Workshop Devices V2 chỉ trả thiết bị của USER thuộc dealerA, loại bỏ thiết bị của agentA
        mockMvc.perform(get("/api/v2/dealer-portal/devices")
                        .param("status", "ACTIVE")
                        .with(jwtFor(agentA, "AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].username").value("tho_sg_01"));

        // 5) AGENT chưa liên kết đại lý bị chặn 403 DEALER_NOT_LINKED
        mockMvc.perform(get("/api/v2/dealer-portal/workers").with(jwtFor(agentUnlinked, "AGENT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("DEALER_NOT_LINKED"));

        // 6) USER và ADMIN không được gọi endpoint Dealer Portal
        mockMvc.perform(get("/api/v2/dealer-portal/workers").with(jwtFor(workerA, "USER")))
                .andExpect(status().isForbidden());
    }
}
