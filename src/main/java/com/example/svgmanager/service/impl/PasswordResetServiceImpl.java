package com.example.svgmanager.service.impl;

import com.example.svgmanager.dto.request.ConfirmResetPasswordRequest;
import com.example.svgmanager.dto.request.ForgotPasswordRequest;
import com.example.svgmanager.dto.request.ValidateResetTokenRequest;
import com.example.svgmanager.dto.response.ForgotPasswordResponse;
import com.example.svgmanager.dto.response.ResetPasswordResponse;
import com.example.svgmanager.dto.response.ValidateResetTokenResponse;
import com.example.svgmanager.entity.PasswordResetToken;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.exception.BadRequestException;
import com.example.svgmanager.exception.RateLimitExceededException;
import com.example.svgmanager.repository.PasswordResetTokenRepository;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.service.AuditLogService;
import com.example.svgmanager.service.EmailService;
import com.example.svgmanager.service.KeycloakUserService;
import com.example.svgmanager.service.PasswordResetService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class PasswordResetServiceImpl implements PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetServiceImpl.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final Set<String> COMMON_PASSWORDS = Set.of(
            "password", "password123", "password123!", "12345678", "123456789", "admin123",
            "admin123!", "pcut123!", "pcut123456", "admin@123", "admin@123456", "qwertyuiop"
    );

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final EmailService emailService;
    private final KeycloakUserService keycloakUserService;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    @Value("${app.password-reset.token-expiry-minutes:${PASSWORD_RESET_TOKEN_EXPIRY_MINUTES:15}}")
    private int tokenExpiryMinutes = 15;

    @Value("${app.password-reset.resend-cooldown-seconds:${PASSWORD_RESET_RESEND_COOLDOWN_SECONDS:60}}")
    private int resendCooldownSeconds = 60;

    @Value("${app.password-reset.max-requests-per-hour:${PASSWORD_RESET_MAX_REQUESTS_PER_HOUR:5}}")
    private int maxRequestsPerHour = 5;

    // In-memory IP-based rate limiting cache for token validation brute-force protection
    private final ConcurrentHashMap<String, FailedAttemptTracker> ipFailedAttempts = new ConcurrentHashMap<>();

    private record FailedAttemptTracker(int attempts, long lastAttemptTimeMillis) {}

    public PasswordResetServiceImpl(
            UserRepository userRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            EmailService emailService,
            KeycloakUserService keycloakUserService,
            PasswordEncoder passwordEncoder,
            AuditLogService auditLogService
    ) {
        this.userRepository = userRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.emailService = emailService;
        this.keycloakUserService = keycloakUserService;
        this.passwordEncoder = passwordEncoder;
        this.auditLogService = auditLogService;
    }

    @Override
    @Transactional
    public ForgotPasswordResponse processForgotPassword(ForgotPasswordRequest request, String clientIp, String userAgent) {
        String email = request.getEmail();
        log.info("[PASSWORD_RESET_REQUEST] Received forgot password request for email='{}' from ip='{}'",
                maskEmail(email), clientIp);

        // 1. Check IP rate limit (max 10 requests / hour per IP)
        if (StringUtils.hasText(clientIp)) {
            LocalDateTime oneHourAgo = LocalDateTime.now().minusHours(1);
            long ipRequestsLastHour = passwordResetTokenRepository.countByRequestIpAndCreatedAtAfter(clientIp, oneHourAgo);
            if (ipRequestsLastHour >= (maxRequestsPerHour * 2L)) {
                log.warn("[PASSWORD_RESET_RATE_LIMITED] IP '{}' exceeded hourly forgot password limit ({})", clientIp, ipRequestsLastHour);
                if (auditLogService != null) {
                    auditLogService.log("anonymous", "ANONYMOUS", "PASSWORD_RESET_RATE_LIMITED", "PasswordReset", null,
                            "IP " + clientIp + " exceeded hourly limit");
                }
                throw new RateLimitExceededException("Bạn đã gửi quá nhiều yêu cầu từ địa chỉ IP này. Vui lòng thử lại sau 1 giờ.");
            }
        }

        // 2. Lookup user by email (case-insensitive, not deleted)
        Optional<User> userOpt = userRepository.findByEmailIgnoreCaseAndDeletedFalse(email);

        if (userOpt.isEmpty()) {
            log.info("[PASSWORD_RESET_ENUM_PROTECTION] Email '{}' does not exist in system. Returning generic response.", maskEmail(email));
            if (auditLogService != null) {
                auditLogService.log("anonymous", "ANONYMOUS", "PASSWORD_RESET_REQUESTED", "User", null,
                        "Email " + maskEmail(email) + " not found (generic response returned) | IP: " + clientIp);
            }
            simulateDelay();
            return ForgotPasswordResponse.ofGeneric();
        }

        User user = userOpt.get();

        // 3. Verify user status
        if (!user.isEnabled()) {
            log.warn("[PASSWORD_RESET_DISABLED_USER] User id={} ('{}') is disabled. Cannot reset password.", user.getId(), user.getUsername());
            if (auditLogService != null) {
                auditLogService.log(user.getUsername(), user.getRole() != null ? user.getRole().name() : "USER",
                        "PASSWORD_RESET_REQUESTED", "User", user.getId(),
                        user.getDealer() != null ? user.getDealer().getId() : null,
                        user.getDealer() != null ? user.getDealer().getName() : null,
                        null, "ACCOUNT_DISABLED", null, null,
                        "User account disabled (generic response returned) | IP: " + clientIp);
            }
            simulateDelay();
            return ForgotPasswordResponse.ofGeneric();
        }

        // 4. Check user rate limiting: Cooldown between requests
        Optional<PasswordResetToken> lastTokenOpt = passwordResetTokenRepository.findTopByUserIdOrderByCreatedAtDesc(user.getId());
        if (lastTokenOpt.isPresent()) {
            LocalDateTime lastCreatedAt = lastTokenOpt.get().getCreatedAt();
            long secondsSinceLast = java.time.Duration.between(lastCreatedAt, LocalDateTime.now()).getSeconds();
            if (secondsSinceLast < resendCooldownSeconds) {
                long waitTime = resendCooldownSeconds - secondsSinceLast;
                log.warn("[PASSWORD_RESET_COOLDOWN] User id={} hit cooldown. Must wait {}s", user.getId(), waitTime);
                throw new RateLimitExceededException("Vui lòng đợi " + waitTime + " giây trước khi yêu cầu gửi lại email đặt lại mật khẩu.");
            }
        }

        // 5. Check user hourly request cap
        LocalDateTime oneHourAgo = LocalDateTime.now().minusHours(1);
        long userRequestsLastHour = passwordResetTokenRepository.countByUserIdAndCreatedAtAfter(user.getId(), oneHourAgo);
        if (userRequestsLastHour >= maxRequestsPerHour) {
            log.warn("[PASSWORD_RESET_HOURLY_LIMIT] User id={} exceeded max {} requests per hour", user.getId(), maxRequestsPerHour);
            throw new RateLimitExceededException("Bạn đã vượt quá số lần yêu cầu đặt lại mật khẩu (" + maxRequestsPerHour + " lần/giờ). Vui lòng thử lại sau 1 giờ.");
        }

        // 6. Invalidate previous unused reset tokens for this user
        int revokedCount = passwordResetTokenRepository.revokeAllActiveTokensByUserId(user.getId());
        if (revokedCount > 0) {
            log.info("[PASSWORD_RESET_REVOKED_OLD] Revoked {} old active tokens for user id={}", revokedCount, user.getId());
        }

        // 7. Generate Cryptographically Secure Random Token (32 bytes = 256 bits)
        byte[] tokenBytes = new byte[32];
        SECURE_RANDOM.nextBytes(tokenBytes);
        String rawToken = HexFormat.of().formatHex(tokenBytes);
        String tokenHash = hashToken(rawToken);

        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(tokenExpiryMinutes);

        // 8. Save token record
        PasswordResetToken tokenRecord = new PasswordResetToken(user, tokenHash, expiresAt, clientIp, userAgent);
        passwordResetTokenRepository.save(tokenRecord);

        // 9. Send email containing rawToken
        emailService.sendPasswordResetEmail(user.getEmail(), user.getFullName(), rawToken);

        // 10. Audit log
        if (auditLogService != null) {
            auditLogService.log(user.getUsername(), user.getRole() != null ? user.getRole().name() : "USER",
                    "PASSWORD_RESET_REQUESTED", "PasswordResetToken", tokenRecord.getId(),
                    user.getDealer() != null ? user.getDealer().getId() : null,
                    user.getDealer() != null ? user.getDealer().getName() : null,
                    null, "SUCCESS", null, null,
                    "Reset token generated (expires in " + tokenExpiryMinutes + "m) | IP: " + clientIp);
        }

        return ForgotPasswordResponse.ofGeneric();
    }

    @Override
    @Transactional(readOnly = true)
    public ValidateResetTokenResponse validateResetToken(ValidateResetTokenRequest request, String clientIp) {
        checkIpBruteForce(clientIp);

        String rawToken = request.getToken();
        if (!StringUtils.hasText(rawToken) || rawToken.length() < 16) {
            recordIpFailure(clientIp);
            return ValidateResetTokenResponse.invalid("Mã đặt lại mật khẩu không hợp lệ.");
        }

        String tokenHash = hashToken(rawToken);
        Optional<PasswordResetToken> tokenOpt = passwordResetTokenRepository.findByTokenHash(tokenHash);

        if (tokenOpt.isEmpty()) {
            recordIpFailure(clientIp);
            log.warn("[PASSWORD_RESET_TOKEN_INVALID] Token hash not found. IP={}", clientIp);
            return ValidateResetTokenResponse.invalid("Đường dẫn đặt lại mật khẩu không hợp lệ hoặc không tồn tại.");
        }

        PasswordResetToken token = tokenOpt.get();

        if (token.getUsedAt() != null) {
            return ValidateResetTokenResponse.invalid("Đường dẫn đặt lại mật khẩu này đã được sử dụng trước đó. Vui lòng gửi yêu cầu mới.");
        }

        if (token.getRevokedAt() != null) {
            return ValidateResetTokenResponse.invalid("Đường dẫn đặt lại mật khẩu này đã bị thu hồi do bạn đã tạo yêu cầu mới. Vui lòng kiểm tra email mới nhất.");
        }

        if (token.getExpiresAt().isBefore(LocalDateTime.now())) {
            return ValidateResetTokenResponse.invalid("Đường dẫn đặt lại mật khẩu đã hết hạn (chỉ có hiệu lực trong " + tokenExpiryMinutes + " phút). Vui lòng yêu cầu lại.");
        }

        User user = token.getUser();
        if (user == null || user.isDeleted() || !user.isEnabled()) {
            return ValidateResetTokenResponse.invalid("Tài khoản người dùng liên kết không còn hoạt động.");
        }

        // Valid token
        resetIpFailure(clientIp);
        return ValidateResetTokenResponse.valid(maskEmail(user.getEmail()));
    }

    @Override
    @Transactional
    public ResetPasswordResponse resetPassword(ConfirmResetPasswordRequest request, String clientIp, String userAgent) {
        checkIpBruteForce(clientIp);

        String rawToken = request.getToken();
        String newPassword = request.getNewPassword();
        String confirmPassword = request.getConfirmPassword();

        // 1. Password confirmation check
        if (!newPassword.equals(confirmPassword)) {
            throw new BadRequestException("Xác nhận mật khẩu mới không trùng khớp.", "PASSWORDS_DO_NOT_MATCH");
        }

        // 2. Common password dictionary check
        if (COMMON_PASSWORDS.contains(newPassword.toLowerCase())) {
            throw new BadRequestException("Mật khẩu này quá phổ biến và dễ đoán. Vui lòng chọn mật khẩu phức tạp hơn.", "PASSWORD_TOO_COMMON");
        }

        // 3. Pessimistic lock token row for atomic usage & concurrency protection
        String tokenHash = hashToken(rawToken);
        PasswordResetToken token = passwordResetTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> {
                    recordIpFailure(clientIp);
                    return new BadRequestException("Đường dẫn đặt lại mật khẩu không hợp lệ hoặc không tồn tại.", "TOKEN_INVALID");
                });

        // 4. Verify token state
        if (token.getUsedAt() != null) {
            throw new BadRequestException("Đường dẫn đặt lại mật khẩu này đã được sử dụng.", "TOKEN_ALREADY_USED");
        }

        if (token.getRevokedAt() != null) {
            throw new BadRequestException("Đường dẫn đặt lại mật khẩu này đã bị thu hồi.", "TOKEN_REVOKED");
        }

        if (token.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("Đường dẫn đặt lại mật khẩu đã hết hạn. Vui lòng yêu cầu lại.", "TOKEN_EXPIRED");
        }

        User user = token.getUser();
        if (user == null || user.isDeleted() || !user.isEnabled()) {
            throw new BadRequestException("Tài khoản người dùng không còn hoạt động.", "ACCOUNT_DISABLED");
        }

        // 5. Mark token as used atomically
        token.setUsedAt(LocalDateTime.now());
        passwordResetTokenRepository.save(token);

        // 6. Revoke any other remaining active tokens for this user
        passwordResetTokenRepository.revokeAllActiveTokensByUserId(user.getId());

        // 7. Sync new password to Keycloak
        if (StringUtils.hasText(user.getKeycloakUserId())) {
            try {
                keycloakUserService.resetPassword(user.getKeycloakUserId(), newPassword);
                log.info("[PASSWORD_RESET_KEYCLOAK_SYNC] Updated Keycloak password for user '{}' ({})",
                        user.getUsername(), user.getKeycloakUserId());
            } catch (Exception e) {
                log.error("[PASSWORD_RESET_KEYCLOAK_FAILED] Failed to sync password to Keycloak for user '{}': {}",
                        user.getUsername(), e.getMessage());
                throw new BadRequestException("Lỗi cập nhật mật khẩu trên hệ thống xác thực: " + e.getMessage(), "KEYCLOAK_SYNC_FAILED");
            }

            // 8. Revoke all active sessions and refresh tokens in Keycloak
            try {
                keycloakUserService.logoutUser(user.getKeycloakUserId());
                log.info("[PASSWORD_RESET_SESSIONS_REVOKED] Revoked all active Keycloak sessions for user '{}'", user.getUsername());
            } catch (Exception e) {
                log.warn("[PASSWORD_RESET_LOGOUT_WARN] Could not revoke Keycloak sessions for user '{}': {}", user.getUsername(), e.getMessage());
            }
        }

        // 9. Update local database user password & timestamp
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setUpdatedAt(LocalDateTime.now());
        userRepository.save(user);

        // 10. Audit Logging
        if (auditLogService != null) {
            auditLogService.log(user.getUsername(), user.getRole() != null ? user.getRole().name() : "USER",
                    "PASSWORD_RESET_COMPLETED", "User", user.getId(),
                    user.getDealer() != null ? user.getDealer().getId() : null,
                    user.getDealer() != null ? user.getDealer().getName() : null,
                    null, "SUCCESS", null, null,
                    "Password reset successfully via email token | IP: " + clientIp);

            auditLogService.log(user.getUsername(), user.getRole() != null ? user.getRole().name() : "USER",
                    "USER_SESSIONS_REVOKED", "User", user.getId(),
                    user.getDealer() != null ? user.getDealer().getId() : null,
                    user.getDealer() != null ? user.getDealer().getName() : null,
                    null, "SUCCESS", null, null,
                    "Active sessions revoked following password reset | IP: " + clientIp);
        }

        // 11. Send email confirmation
        emailService.sendPasswordResetSuccessEmail(user.getEmail(), user.getFullName());

        resetIpFailure(clientIp);
        return ResetPasswordResponse.ok();
    }

    @Scheduled(cron = "0 0 3 * * ?") // 3:00 AM daily
    @Transactional
    @Override
    public void cleanupExpiredTokens() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(7);
        int deleted = passwordResetTokenRepository.deleteExpiredAndSettledTokens(cutoff);
        if (deleted > 0) {
            log.info("[PASSWORD_RESET_CLEANUP] Deleted {} expired and settled password reset tokens older than 7 days.", deleted);
        }
    }

    private String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    private void checkIpBruteForce(String clientIp) {
        if (!StringUtils.hasText(clientIp)) return;
        FailedAttemptTracker tracker = ipFailedAttempts.get(clientIp);
        if (tracker != null && tracker.attempts() >= 15) {
            long elapsed = System.currentTimeMillis() - tracker.lastAttemptTimeMillis();
            if (elapsed < 15 * 60 * 1000L) { // 15 minutes lockout
                long waitMinutes = ((15 * 60 * 1000L) - elapsed) / 60000L + 1;
                throw new RateLimitExceededException("Phát hiện quá nhiều lần thử không hợp lệ từ địa chỉ IP này. Vui lòng thử lại sau " + waitMinutes + " phút.");
            } else {
                ipFailedAttempts.remove(clientIp);
            }
        }
    }

    private void recordIpFailure(String clientIp) {
        if (!StringUtils.hasText(clientIp)) return;
        ipFailedAttempts.compute(clientIp, (k, v) -> {
            int newAttempts = (v == null) ? 1 : v.attempts() + 1;
            return new FailedAttemptTracker(newAttempts, System.currentTimeMillis());
        });
    }

    private void resetIpFailure(String clientIp) {
        if (StringUtils.hasText(clientIp)) {
            ipFailedAttempts.remove(clientIp);
        }
    }

    private void simulateDelay() {
        try {
            // Constant-time random delay 40-70ms to prevent timing side-channel attacks
            Thread.sleep(40 + SECURE_RANDOM.nextInt(30));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private String maskEmail(String email) {
        if (!StringUtils.hasText(email)) return "***";
        int atIndex = email.indexOf('@');
        if (atIndex <= 1) return "***" + (atIndex >= 0 ? email.substring(atIndex) : "");
        String local = email.substring(0, atIndex);
        String domain = email.substring(atIndex);
        return local.charAt(0) + "***" + local.charAt(local.length() - 1) + domain;
    }
}
