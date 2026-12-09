package com.example.svgmanager.integration;

import com.example.svgmanager.entity.Dealer;
import com.example.svgmanager.entity.Role;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.repository.DealerLogoEventRepository;
import com.example.svgmanager.repository.DealerRepository;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.service.FileStorageService;
import com.example.svgmanager.service.KeycloakUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DealerLogoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DealerRepository dealerRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DealerLogoEventRepository dealerLogoEventRepository;

    @Autowired
    private FileStorageService fileStorageService;

    @MockBean
    private KeycloakUserService keycloakUserService;

    private Dealer dealerA;
    private Dealer dealerB;
    private User adminUser;
    private User agentA;
    private User agentB;
    private User workerA;
    private User workerB;
    private User independentWorker;

    @BeforeEach
    void setUp() {
        dealerA = dealerRepository.save(Dealer.builder().code("DL-LOGO-A").name("Dealer Alpha").status("ACTIVE").build());
        dealerB = dealerRepository.save(Dealer.builder().code("DL-LOGO-B").name("Dealer Beta").status("ACTIVE").build());

        adminUser = userRepository.save(User.builder()
                .username("logo_admin").email("logo_admin@t.vn").keycloakUserId("kc-logo-admin")
                .role(Role.ADMIN).enabled(true).build());
        agentA = userRepository.save(User.builder()
                .username("logo_agent_a").email("logo_agent_a@t.vn").keycloakUserId("kc-logo-agent-a")
                .role(Role.AGENT).dealer(dealerA).enabled(true).build());
        dealerA.setAgentUser(agentA);
        dealerRepository.save(dealerA);

        agentB = userRepository.save(User.builder()
                .username("logo_agent_b").email("logo_agent_b@t.vn").keycloakUserId("kc-logo-agent-b")
                .role(Role.AGENT).dealer(dealerB).enabled(true).build());
        dealerB.setAgentUser(agentB);
        dealerRepository.save(dealerB);

        workerA = userRepository.save(User.builder()
                .username("logo_worker_a").email("logo_worker_a@t.vn").keycloakUserId("kc-logo-worker-a")
                .role(Role.USER).dealer(dealerA).enabled(true).build());
        workerB = userRepository.save(User.builder()
                .username("logo_worker_b").email("logo_worker_b@t.vn").keycloakUserId("kc-logo-worker-b")
                .role(Role.USER).dealer(dealerB).enabled(true).build());
        independentWorker = userRepository.save(User.builder()
                .username("logo_worker_solo").email("logo_worker_solo@t.vn").keycloakUserId("kc-logo-worker-solo")
                .role(Role.USER).dealer(null).enabled(true).build());
    }

    @Test
    @DisplayName("Dealer AGENT CRUD lifecycle + ETag 304 + History + Internal V2 sync")
    void dealerSelfServiceLifecycle_AndInternalSync() throws Exception {
        // 1. Initial GET /me/logo => hasLogo=false
        mockMvc.perform(get("/api/v2/dealers/me/logo").with(asRole("kc-logo-agent-a", "logo_agent_a", "ROLE_AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dealerId").value(dealerA.getId()))
                .andExpect(jsonPath("$.hasLogo").value(false))
                .andExpect(jsonPath("$.logoUrl").value(nullValue()))
                .andExpect(jsonPath("$.logoVersion").value(0));

        // 2. Upload PNG logo
        byte[] pngBytes = createPngBytes(120, 60);
        MockMultipartFile pngFile = new MockMultipartFile("file", "alpha-logo.png", "image/png", pngBytes);

        mockMvc.perform(multipart("/api/v2/dealers/me/logo")
                        .file(pngFile)
                        .with(asRole("kc-logo-agent-a", "logo_agent_a", "ROLE_AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasLogo").value(true))
                .andExpect(jsonPath("$.logoVersion").value(1))
                .andExpect(jsonPath("$.originalFilename").value("alpha-logo.png"))
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.width").value(120))
                .andExpect(jsonPath("$.height").value(60))
                .andExpect(jsonPath("$.logoUrl").value("/api/v2/dealers/me/logo/file?v=1"));

        String firstStorageKey = dealerRepository.findById(dealerA.getId()).orElseThrow().getLogoStorageKey();
        assertThat(Files.exists(fileStorageService.getRootLocation().resolve(firstStorageKey))).isTrue();

        // 3. Binary fetch + ETag 304 + Download attachment
        MvcResult fileRes = mockMvc.perform(get("/api/v2/dealers/me/logo/file")
                        .with(asRole("kc-logo-agent-a", "logo_agent_a", "ROLE_AGENT")))
                .andExpect(status().isOk())
                .andExpect(header().exists(HttpHeaders.ETAG))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(pngBytes))
                .andReturn();
        String fileEtag = fileRes.getResponse().getHeader(HttpHeaders.ETAG);

        mockMvc.perform(get("/api/v2/dealers/me/logo/file")
                        .header(HttpHeaders.IF_NONE_MATCH, fileEtag)
                        .with(asRole("kc-logo-agent-a", "logo_agent_a", "ROLE_AGENT")))
                .andExpect(status().isNotModified());

        mockMvc.perform(get("/api/v2/dealers/me/logo/file?download=true")
                        .with(asRole("kc-logo-agent-a", "logo_agent_a", "ROLE_AGENT")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment")));

        // 4. Cutting app user A fetches Internal Branding V2 => sees Alpha logo
        MvcResult internalRes = mockMvc.perform(get("/api/internal/v2/branding")
                        .with(asRole("kc-logo-worker-a", "logo_worker_a", "ROLE_USER")))
                .andExpect(status().isOk())
                .andExpect(header().exists(HttpHeaders.ETAG))
                .andExpect(jsonPath("$.hasLogo").value(true))
                .andExpect(jsonPath("$.logoVersion").value(1))
                .andExpect(jsonPath("$.logoUrl").value("/api/internal/v2/branding/logo?v=1"))
                .andExpect(jsonPath("$.dealer.id").value(dealerA.getId()))
                .andExpect(jsonPath("$.dealer.branding.hasLogo").value(true))
                .andReturn();
        String brandingEtagV1 = internalRes.getResponse().getHeader(HttpHeaders.ETAG);

        mockMvc.perform(get("/api/internal/v2/branding")
                        .header(HttpHeaders.IF_NONE_MATCH, brandingEtagV1)
                        .with(asRole("kc-logo-worker-a", "logo_worker_a", "ROLE_USER")))
                .andExpect(status().isNotModified());

        mockMvc.perform(get("/api/internal/v2/branding/logo")
                        .with(asRole("kc-logo-worker-a", "logo_worker_a", "ROLE_USER")))
                .andExpect(status().isOk())
                .andExpect(content().bytes(pngBytes));

        // 5. Cutting app user B (no logo) & solo user get default PCUT branding
        mockMvc.perform(get("/api/internal/v2/branding")
                        .with(asRole("kc-logo-worker-b", "logo_worker_b", "ROLE_USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasLogo").value(false))
                .andExpect(jsonPath("$.logoUrl").value(nullValue()))
                .andExpect(jsonPath("$.dealer.id").value(dealerB.getId()))
                .andExpect(jsonPath("$.dealer.branding.defaultLogo").value(true));

        mockMvc.perform(get("/api/internal/v2/branding/logo")
                        .with(asRole("kc-logo-worker-b", "logo_worker_b", "ROLE_USER")))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/internal/v2/branding")
                        .with(asRole("kc-logo-worker-solo", "logo_worker_solo", "ROLE_USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dealer").value(nullValue()))
                .andExpect(jsonPath("$.hasLogo").value(false))
                .andExpect(jsonPath("$.defaultBrandName").value("PCUT"));

        // 6. Update with sanitized SVG via PUT => version bumps to 2, branding cache invalidated
        String dirtySvg = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"100\" height=\"50\" onclick=\"alert(1)\">"
                + "<script>evil()</script><circle cx=\"50\" cy=\"25\" r=\"20\"/></svg>";
        MockMultipartFile svgFile = new MockMultipartFile("file", "alpha-new.svg", "image/svg+xml", dirtySvg.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v2/dealers/me/logo")
                        .file(svgFile)
                        .with(req -> { req.setMethod("PUT"); return req; })
                        .with(asRole("kc-logo-agent-a", "logo_agent_a", "ROLE_AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.logoVersion").value(2))
                .andExpect(jsonPath("$.contentType").value("image/svg+xml"));

        // Old ETag must no longer return 304
        mockMvc.perform(get("/api/internal/v2/branding")
                        .header(HttpHeaders.IF_NONE_MATCH, brandingEtagV1)
                        .with(asRole("kc-logo-worker-a", "logo_worker_a", "ROLE_USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.logoVersion").value(2))
                .andExpect(jsonPath("$.logoUrl").value("/api/internal/v2/branding/logo?v=2"));

        mockMvc.perform(get("/api/internal/v2/branding/logo")
                        .with(asRole("kc-logo-worker-a", "logo_worker_a", "ROLE_USER")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", containsString("sandbox")))
                .andExpect(content().string(containsString("<circle")));

        // 7. Worker switches dealer (from B to A) => immediately gets Alpha logo
        workerB.setDealer(dealerA);
        userRepository.saveAndFlush(workerB);
        mockMvc.perform(get("/api/internal/v2/branding")
                        .with(asRole("kc-logo-worker-b", "logo_worker_b", "ROLE_USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dealer.id").value(dealerA.getId()))
                .andExpect(jsonPath("$.hasLogo").value(true))
                .andExpect(jsonPath("$.logoVersion").value(2));

        // 8. Delete logo => version 3, hasLogo=false, internal branding returns default
        mockMvc.perform(delete("/api/v2/dealers/me/logo")
                        .with(asRole("kc-logo-agent-a", "logo_agent_a", "ROLE_AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasLogo").value(false))
                .andExpect(jsonPath("$.logoUrl").value(nullValue()))
                .andExpect(jsonPath("$.logoVersion").value(3));

        mockMvc.perform(get("/api/internal/v2/branding")
                        .with(asRole("kc-logo-worker-a", "logo_worker_a", "ROLE_USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasLogo").value(false))
                .andExpect(jsonPath("$.logoUrl").value(nullValue()))
                .andExpect(jsonPath("$.logoVersion").value(3));

        // 9. History contains CREATED, UPDATED, DELETED
        mockMvc.perform(get("/api/v2/dealers/me/logo/history")
                        .with(asRole("kc-logo-agent-a", "logo_agent_a", "ROLE_AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].action").value("DEALER_LOGO_DELETED"))
                .andExpect(jsonPath("$.content[1].action").value("DEALER_LOGO_UPDATED"))
                .andExpect(jsonPath("$.content[2].action").value("DEALER_LOGO_CREATED"));
    }

    @Test
    @DisplayName("RBAC & Tenant Isolation: Dealer cannot access/modify other dealer, USER forbidden CRUD, ADMIN manages all")
    void rbacAndTenantIsolation_Enforced() throws Exception {
        byte[] pngBytes = createPngBytes(80, 80);

        // Agent A tries to access/upload/delete Dealer B => 403 Forbidden
        mockMvc.perform(get("/api/v2/dealers/" + dealerB.getId() + "/logo")
                        .with(asRole("kc-logo-agent-a", "logo_agent_a", "ROLE_AGENT")))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/api/v2/dealers/" + dealerB.getId() + "/logo")
                        .file(new MockMultipartFile("file", "hack.png", "image/png", pngBytes))
                        .with(asRole("kc-logo-agent-a", "logo_agent_a", "ROLE_AGENT")))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v2/dealers/" + dealerB.getId() + "/logo")
                        .with(asRole("kc-logo-agent-a", "logo_agent_a", "ROLE_AGENT")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v2/dealers/logo-history?dealerId=" + dealerB.getId())
                        .with(asRole("kc-logo-agent-a", "logo_agent_a", "ROLE_AGENT")))
                .andExpect(status().isForbidden());

        // Agent A tries passing ?dealerId=B to /me/logo => still strictly resolved to Dealer A
        mockMvc.perform(get("/api/v2/dealers/me/logo?dealerId=" + dealerB.getId())
                        .with(asRole("kc-logo-agent-a", "logo_agent_a", "ROLE_AGENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dealerId").value(dealerA.getId()));

        // Normal USER cannot CRUD logos
        mockMvc.perform(get("/api/v2/dealers/me/logo")
                        .with(asRole("kc-logo-worker-a", "logo_worker_a", "ROLE_USER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/api/v2/dealers/" + dealerA.getId() + "/logo")
                        .file(new MockMultipartFile("file", "user.png", "image/png", pngBytes))
                        .with(asRole("kc-logo-worker-a", "logo_worker_a", "ROLE_USER")))
                .andExpect(status().isForbidden());

        // ADMIN can upload, inspect, download, view all-dealer history, and delete Dealer B logo
        mockMvc.perform(multipart("/api/v2/dealers/" + dealerB.getId() + "/logo")
                        .file(new MockMultipartFile("file", "beta-admin.png", "image/png", pngBytes))
                        .with(asRole("kc-logo-admin", "logo_admin", "ROLE_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dealerId").value(dealerB.getId()))
                .andExpect(jsonPath("$.hasLogo").value(true))
                .andExpect(jsonPath("$.logoUpdatedBy").value("logo_admin"));

        mockMvc.perform(get("/api/v2/dealers/logo-history")
                        .with(asRole("kc-logo-admin", "logo_admin", "ROLE_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].dealerId").value(dealerB.getId()))
                .andExpect(jsonPath("$.content[0].actorRole").value("ADMIN"));

        mockMvc.perform(delete("/api/v2/dealers/" + dealerB.getId() + "/logo")
                        .with(asRole("kc-logo-admin", "logo_admin", "ROLE_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasLogo").value(false));

        // Unlinked AGENT => 403 with DEALER_NOT_LINKED (instead of generic FORBIDDEN)
        userRepository.save(User.builder()
                .username("logo_agent_unlinked").email("unlinked@t.vn").keycloakUserId("kc-logo-agent-unlinked")
                .role(Role.AGENT).dealer(null).enabled(true).build());
        mockMvc.perform(get("/api/v2/dealers/me/logo")
                        .with(asRole("kc-logo-agent-unlinked", "logo_agent_unlinked", "ROLE_AGENT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("DEALER_NOT_LINKED"));
    }

    private static JwtRequestPostProcessor asRole(String kcId, String username, String role) {
        return jwt().jwt(j -> j.subject(kcId).claim("preferred_username", username))
                .authorities(new SimpleGrantedAuthority(role));
    }

    private static byte[] createPngBytes(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
