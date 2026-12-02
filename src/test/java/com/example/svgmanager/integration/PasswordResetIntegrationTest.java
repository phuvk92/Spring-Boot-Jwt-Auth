package com.example.svgmanager.integration;

import com.example.svgmanager.dto.request.ConfirmResetPasswordRequest;
import com.example.svgmanager.dto.request.ForgotPasswordRequest;
import com.example.svgmanager.dto.request.ValidateResetTokenRequest;
import com.example.svgmanager.entity.PasswordResetToken;
import com.example.svgmanager.entity.Role;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.repository.PasswordResetTokenRepository;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.service.EmailService;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PasswordResetIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private EmailService emailService;

    @MockBean
    private KeycloakUserService keycloakUserService;

    private User testUser;

    @BeforeEach
    void setUp() {
        passwordResetTokenRepository.deleteAll();
        userRepository.deleteAll();

        testUser = new User();
        testUser.setUsername("testadmin");
        testUser.setEmail("admin@pcut.vn");
        testUser.setPassword(passwordEncoder.encode("OldSecretPass123!"));
        testUser.setFullName("Admin PCUT");
        testUser.setRole(Role.ADMIN);
        testUser.setEnabled(true);
        testUser.setDeleted(false);
        testUser.setKeycloakUserId("kc-testadmin-uuid");
        testUser = userRepository.save(testUser);
    }

    private String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    @DisplayName("Gửi yêu cầu quên mật khẩu với email tồn tại -> 200 OK, tạo token và gửi email")
    void forgotPassword_ExistingEmail_ReturnsSuccess() throws Exception {
        ForgotPasswordRequest request = new ForgotPasswordRequest("admin@pcut.vn");

        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Nếu địa chỉ email này đã được đăng ký trong hệ thống, chúng tôi sẽ gửi hướng dẫn đặt lại mật khẩu. Vui lòng kiểm tra hộp thư đến và thư rác."))
                .andExpect(jsonPath("$.success").value(true));

        long count = passwordResetTokenRepository.count();
        assertThat(count).isEqualTo(1L);

        PasswordResetToken token = passwordResetTokenRepository.findAll().get(0);
        assertThat(token.getUser().getId()).isEqualTo(testUser.getId());
        assertThat(token.getTokenHash()).isNotBlank();
        assertThat(token.getUsedAt()).isNull();

        verify(emailService).sendPasswordResetEmail(eq("admin@pcut.vn"), eq("Admin PCUT"), anyString());
    }

    @Test
    @DisplayName("Gửi yêu cầu quên mật khẩu với email không tồn tại -> 200 OK với cùng thông báo (tránh enum)")
    void forgotPassword_NonExistingEmail_ReturnsGenericSuccess() throws Exception {
        ForgotPasswordRequest request = new ForgotPasswordRequest("unknown@pcut.vn");

        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Nếu địa chỉ email này đã được đăng ký trong hệ thống, chúng tôi sẽ gửi hướng dẫn đặt lại mật khẩu. Vui lòng kiểm tra hộp thư đến và thư rác."))
                .andExpect(jsonPath("$.success").value(true));

        long count = passwordResetTokenRepository.count();
        assertThat(count).isEqualTo(0L);
    }

    @Test
    @DisplayName("Gửi yêu cầu quên mật khẩu liên tục dưới 60s -> 429 Too Many Requests (Rate limit cooldown)")
    void forgotPassword_CooldownViolation_Returns429() throws Exception {
        ForgotPasswordRequest request = new ForgotPasswordRequest("admin@pcut.vn");

        // First request succeeds
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        // Immediate second request fails with 429
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("Kiểm tra token hợp lệ -> valid = true và maskedEmail chính xác")
    void validateResetToken_ValidToken_ReturnsValid() throws Exception {
        String rawToken = "raw-secret-token-abcdef12345678901234";
        String tokenHash = hashToken(rawToken);

        PasswordResetToken token = new PasswordResetToken();
        token.setUser(testUser);
        token.setTokenHash(tokenHash);
        token.setExpiresAt(LocalDateTime.now().plusMinutes(15));
        token.setCreatedAt(LocalDateTime.now());
        token.setRequestIp("127.0.0.1");
        passwordResetTokenRepository.save(token);

        ValidateResetTokenRequest request = new ValidateResetTokenRequest(rawToken);

        mockMvc.perform(post("/api/auth/reset-password/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.maskedEmail").value("a***n@pcut.vn"));
    }

    @Test
    @DisplayName("Kiểm tra token đã hết hạn -> valid = false")
    void validateResetToken_ExpiredToken_ReturnsInvalid() throws Exception {
        String rawToken = "raw-secret-token-expired-123456";
        String tokenHash = hashToken(rawToken);

        PasswordResetToken token = new PasswordResetToken();
        token.setUser(testUser);
        token.setTokenHash(tokenHash);
        token.setExpiresAt(LocalDateTime.now().minusMinutes(5));
        token.setCreatedAt(LocalDateTime.now().minusMinutes(20));
        token.setRequestIp("127.0.0.1");
        passwordResetTokenRepository.save(token);

        ValidateResetTokenRequest request = new ValidateResetTokenRequest(rawToken);

        mockMvc.perform(post("/api/auth/reset-password/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.message").value("Đường dẫn đặt lại mật khẩu đã hết hạn (chỉ có hiệu lực trong 15 phút). Vui lòng yêu cầu lại."));
    }

    @Test
    @DisplayName("Kiểm tra token đã sử dụng -> valid = false")
    void validateResetToken_UsedToken_ReturnsInvalid() throws Exception {
        String rawToken = "raw-secret-token-used-123456";
        String tokenHash = hashToken(rawToken);

        PasswordResetToken token = new PasswordResetToken();
        token.setUser(testUser);
        token.setTokenHash(tokenHash);
        token.setExpiresAt(LocalDateTime.now().plusMinutes(10));
        token.setUsedAt(LocalDateTime.now().minusMinutes(1));
        token.setCreatedAt(LocalDateTime.now().minusMinutes(5));
        token.setRequestIp("127.0.0.1");
        passwordResetTokenRepository.save(token);

        ValidateResetTokenRequest request = new ValidateResetTokenRequest(rawToken);

        mockMvc.perform(post("/api/auth/reset-password/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.message").value("Đường dẫn đặt lại mật khẩu này đã được sử dụng trước đó. Vui lòng gửi yêu cầu mới."));
    }

    @Test
    @DisplayName("Đặt lại mật khẩu thành công -> Cập nhật Keycloak & DB, đánh dấu used, thu hồi session")
    void resetPassword_Success() throws Exception {
        String rawToken = "raw-secret-token-for-reset-99999";
        String tokenHash = hashToken(rawToken);

        PasswordResetToken token = new PasswordResetToken();
        token.setUser(testUser);
        token.setTokenHash(tokenHash);
        token.setExpiresAt(LocalDateTime.now().plusMinutes(15));
        token.setCreatedAt(LocalDateTime.now());
        token.setRequestIp("127.0.0.1");
        token = passwordResetTokenRepository.save(token);

        ConfirmResetPasswordRequest request = new ConfirmResetPasswordRequest(
                rawToken,
                "NewSecurePassword123!@#",
                "NewSecurePassword123!@#"
        );

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Đặt lại mật khẩu thành công. Vui lòng đăng nhập bằng mật khẩu mới."));

        // Verify token used in DB
        PasswordResetToken updatedToken = passwordResetTokenRepository.findById(token.getId()).orElseThrow();
        assertThat(updatedToken.getUsedAt()).isNotNull();

        // Verify password updated in DB
        User updatedUser = userRepository.findById(testUser.getId()).orElseThrow();
        assertThat(passwordEncoder.matches("NewSecurePassword123!@#", updatedUser.getPassword())).isTrue();

        // Verify Keycloak called
        verify(keycloakUserService).resetPassword("kc-testadmin-uuid", "NewSecurePassword123!@#");
        verify(keycloakUserService).logoutUser("kc-testadmin-uuid");

        // Verify token reuse fails
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Đặt lại mật khẩu với xác nhận không khớp -> 400 Bad Request")
    void resetPassword_PasswordsDoNotMatch_Returns400() throws Exception {
        ConfirmResetPasswordRequest request = new ConfirmResetPasswordRequest(
                "any-token",
                "NewSecurePassword123!@#",
                "DifferentPassword123!@#"
        );

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Đặt lại mật khẩu với mật khẩu thông dụng yếu -> 400 Bad Request")
    void resetPassword_CommonPassword_Returns400() throws Exception {
        ConfirmResetPasswordRequest request = new ConfirmResetPasswordRequest(
                "any-token",
                "password123!",
                "password123!"
        );

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }
}
