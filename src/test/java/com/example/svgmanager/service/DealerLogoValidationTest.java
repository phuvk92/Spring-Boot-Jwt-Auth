package com.example.svgmanager.service;

import com.example.svgmanager.dto.response.DealerLogoResponse;
import com.example.svgmanager.entity.Dealer;
import com.example.svgmanager.entity.DealerLogoEvent;
import com.example.svgmanager.entity.Role;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.exception.BadRequestException;
import com.example.svgmanager.exception.InvalidSvgException;
import com.example.svgmanager.exception.PayloadTooLargeException;
import com.example.svgmanager.repository.DealerLogoEventRepository;
import com.example.svgmanager.repository.DealerRepository;
import com.example.svgmanager.security.CurrentUserService;
import com.example.svgmanager.service.impl.DealerLogoServiceImpl;
import com.example.svgmanager.service.impl.FileStorageServiceImpl;
import com.example.svgmanager.service.impl.SvgSanitizerServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DealerLogoValidationTest {

    @TempDir
    Path tempDir;

    @Mock
    private DealerRepository dealerRepository;
    @Mock
    private DealerLogoEventRepository dealerLogoEventRepository;
    @Mock
    private CurrentUserService currentUserService;
    @Mock
    private AuditLogService auditLogService;

    private FileStorageServiceImpl fileStorageService;
    private DealerLogoServiceImpl service;

    private Dealer dealer;
    private User agentUser;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        fileStorageService = new FileStorageServiceImpl(tempDir.toString());
        fileStorageService.init();
        SvgSanitizerServiceImpl svgSanitizerService = new SvgSanitizerServiceImpl();

        service = new DealerLogoServiceImpl(
                dealerRepository,
                dealerLogoEventRepository,
                currentUserService,
                fileStorageService,
                svgSanitizerService,
                auditLogService,
                2_097_152L,
                4096,
                4096
        );

        dealer = Dealer.builder().id(10L).code("DL-TEST").name("Test Auto").status("ACTIVE").build();
        agentUser = User.builder().id(99L).username("agent_test").role(Role.AGENT).dealer(dealer).enabled(true).build();

        when(currentUserService.getCurrentUser()).thenReturn(agentUser);
        when(dealerRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(dealer));
        when(dealerRepository.saveAndFlush(any(Dealer.class))).thenAnswer(inv -> inv.getArgument(0));
        when(dealerLogoEventRepository.save(any(DealerLogoEvent.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @DisplayName("Valid PNG upload stores file cleanly, extracts dimensions, bumps version, logs event")
    void uploadValidPng_Succeeds() throws Exception {
        byte[] png = createPngBytes(160, 80);
        MockMultipartFile file = new MockMultipartFile("file", "../evil/brand-logo.png", "image/png", png);

        DealerLogoResponse res = service.uploadMyDealerLogo(file);

        assertThat(res.hasLogo()).isTrue();
        assertThat(res.logoVersion()).isEqualTo(1L);
        assertThat(res.width()).isEqualTo(160);
        assertThat(res.height()).isEqualTo(80);
        assertThat(res.originalFilename()).isEqualTo("brand-logo.png");
        assertThat(res.contentType()).isEqualTo("image/png");
        assertThat(dealer.getLogoStorageKey()).contains("dealer-logo-10-");
        assertThat(Files.exists(tempDir.resolve(dealer.getLogoStorageKey()))).isTrue();

        ArgumentCaptor<DealerLogoEvent> captor = ArgumentCaptor.forClass(DealerLogoEvent.class);
        verify(dealerLogoEventRepository).save(captor.capture());
        assertThat(captor.getValue().getAction()).isEqualTo("DEALER_LOGO_CREATED");
    }

    @Test
    @DisplayName("Valid VP8L WEBP upload succeeds and extracts width & height")
    void uploadValidWebp_Succeeds() {
        // Minimal valid RIFF + WEBP + VP8L header: 200x100 => w-1=199 (0xC7), h-1=99 (0x63)
        int bits = (199 & 0x3FFF) | ((99 & 0x3FFF) << 14);
        byte[] webp = new byte[30];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, webp, 0, 4);
        System.arraycopy("WEBPVP8L".getBytes(StandardCharsets.US_ASCII), 0, webp, 8, 8);
        webp[20] = 0x2F;
        webp[21] = (byte) (bits & 0xFF);
        webp[22] = (byte) ((bits >> 8) & 0xFF);
        webp[23] = (byte) ((bits >> 16) & 0xFF);
        webp[24] = (byte) ((bits >> 24) & 0xFF);

        MockMultipartFile file = new MockMultipartFile("file", "logo.webp", "image/webp", webp);
        DealerLogoResponse res = service.uploadMyDealerLogo(file);

        assertThat(res.hasLogo()).isTrue();
        assertThat(res.width()).isEqualTo(200);
        assertThat(res.height()).isEqualTo(100);
        assertThat(res.contentType()).isEqualTo("image/webp");
    }

    @Test
    @DisplayName("SVG with XSS script/onload is sanitized before storing")
    void uploadSvg_SanitizesScript() {
        String dirtySvg = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"120\" height=\"40\" onload=\"alert(1)\">"
                + "<script>alert('xss')</script><rect width=\"100\" height=\"30\" fill=\"#2563C9\"/></svg>";
        MockMultipartFile file = new MockMultipartFile("file", "logo.svg", "image/svg+xml", dirtySvg.getBytes(StandardCharsets.UTF_8));

        DealerLogoResponse res = service.uploadMyDealerLogo(file);

        assertThat(res.hasLogo()).isTrue();
        assertThat(res.contentType()).isEqualTo("image/svg+xml");
        assertThat(res.width()).isEqualTo(120);
        assertThat(res.height()).isEqualTo(40);

        byte[] stored = fileStorageService.loadFileAsBytes(dealer.getLogoStorageKey());
        String storedText = new String(stored, StandardCharsets.UTF_8);
        assertThat(storedText).doesNotContain("<script").doesNotContain("onload").contains("<rect");
    }

    @Test
    @DisplayName("SVG with XXE DOCTYPE SYSTEM is rejected")
    void uploadSvgWithXxe_ThrowsInvalidSvg() {
        String xxeSvg = "<?xml version=\"1.0\"?><!DOCTYPE foo SYSTEM \"http://evil.local/xxe\"><svg></svg>";
        MockMultipartFile file = new MockMultipartFile("file", "xxe.svg", "image/svg+xml", xxeSvg.getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.uploadMyDealerLogo(file))
                .isInstanceOf(InvalidSvgException.class);
    }

    @Test
    @DisplayName("Spoofed PNG extension with HTML payload is rejected by magic-byte check")
    void uploadSpoofedPng_Rejected() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "fake.png", "image/png", "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.uploadMyDealerLogo(file))
                .isInstanceOf(BadRequestException.class);
        assertThat(dealer.hasLogo()).isFalse();
    }

    @Test
    @DisplayName("Unsupported EXE/PDF extension is rejected")
    void uploadExecutable_Rejected() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "payload.exe", "application/octet-stream", new byte[]{0x4D, 0x5A, 0x00, 0x01});

        assertThatThrownBy(() -> service.uploadMyDealerLogo(file))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("Oversized file (> 2MB) throws PayloadTooLargeException and leaves existing logo intact")
    void uploadOversizedFile_ThrowsPayloadTooLarge() throws Exception {
        byte[] validPng = createPngBytes(40, 40);
        service.uploadMyDealerLogo(new MockMultipartFile("file", "ok.png", "image/png", validPng));
        String existingKey = dealer.getLogoStorageKey();

        byte[] huge = new byte[2_097_153];
        System.arraycopy(validPng, 0, huge, 0, validPng.length);
        MockMultipartFile oversized = new MockMultipartFile("file", "huge.png", "image/png", huge);

        assertThatThrownBy(() -> service.uploadMyDealerLogo(oversized))
                .isInstanceOf(PayloadTooLargeException.class);
        assertThat(dealer.getLogoStorageKey()).isEqualTo(existingKey);
        assertThat(dealer.getLogoVersion()).isEqualTo(1L);
    }

    private static byte[] createPngBytes(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
