package com.example.svgmanager.service.impl;

import com.example.svgmanager.util.PasswordUtils;

import com.example.svgmanager.dto.internal.InternalChangePasswordRequest;
import com.example.svgmanager.dto.internal.InternalChangePasswordResponse;
import com.example.svgmanager.dto.internal.InternalLoginRequest;
import com.example.svgmanager.dto.internal.InternalLoginResponse;
import com.example.svgmanager.dto.internal.InternalLogoutRequest;
import com.example.svgmanager.dto.internal.InternalLogoutResponse;
import com.example.svgmanager.dto.internal.InternalRefreshTokenRequest;
import com.example.svgmanager.dto.internal.InternalUserResponse;
import com.example.svgmanager.entity.Role;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.entity.UserDevice;
import com.example.svgmanager.exception.BadRequestException;
import com.example.svgmanager.exception.ErrorCodes;
import com.example.svgmanager.exception.ForbiddenException;
import com.example.svgmanager.exception.ServiceUnavailableException;
import com.example.svgmanager.exception.UnauthorizedException;
import com.example.svgmanager.exception.UserAccountExpiredException;
import com.example.svgmanager.repository.UserDeviceRepository;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.security.CurrentUserService;
import com.example.svgmanager.dto.internal.v2.InternalDealerBrandingSummary;
import com.example.svgmanager.service.AuditLogService;
import com.example.svgmanager.service.DealerLogoService;
import com.example.svgmanager.service.InternalAuthService;
import com.example.svgmanager.service.KeycloakSessionService;
import com.example.svgmanager.service.KeycloakUserService;
import com.example.svgmanager.service.LoginSessionTrackingService;
import com.example.svgmanager.service.PasswordPolicyService;
import com.example.svgmanager.service.UserDeviceService;
import com.example.svgmanager.security.TokenClaims;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;

@Service
public class InternalAuthServiceImpl implements InternalAuthService {

    private static final Logger log = LoggerFactory.getLogger(InternalAuthServiceImpl.class);

    private final UserRepository userRepository;
    private final KeycloakUserService keycloakUserService;
    private final CurrentUserService currentUserService;
    private final AuditLogService auditLogService;
    private final UserDeviceService userDeviceService;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final String tokenUri;
    private final String logoutUri;
    private final String revokeUri;
    private final String clientId;

    private LoginSessionTrackingService loginSessionTrackingService;
    private KeycloakSessionService keycloakSessionService;
    private UserDeviceRepository userDeviceRepository;
    private DealerLogoService dealerLogoService;
    private PasswordPolicyService passwordPolicyService = new PasswordPolicyServiceImpl();

    @Autowired(required = false)
    public void setPasswordPolicyService(PasswordPolicyService passwordPolicyService) {
        if (passwordPolicyService != null) {
            this.passwordPolicyService = passwordPolicyService;
        }
    }

    @Autowired
    public InternalAuthServiceImpl(
            UserRepository userRepository,
            KeycloakUserService keycloakUserService,
            CurrentUserService currentUserService,
            AuditLogService auditLogService,
            UserDeviceService userDeviceService,
            ObjectMapper objectMapper,
            @Value("${app.keycloak.token-uri:${KEYCLOAK_AUTH_SERVER_URL:http://localhost:8180}/realms/${KEYCLOAK_REALM:cutting}/protocol/openid-connect/token}") String tokenUri,
            @Value("${app.keycloak.logout-uri:}") String logoutUri,
            @Value("${app.keycloak.client-id:${KEYCLOAK_CLIENT_ID:cutting-manager-web}}") String clientId
    ) {
        this.userRepository = userRepository;
        this.keycloakUserService = keycloakUserService;
        this.currentUserService = currentUserService;
        this.auditLogService = auditLogService;
        this.userDeviceService = userDeviceService;
        this.objectMapper = objectMapper;
        this.tokenUri = tokenUri;
        this.logoutUri = (logoutUri != null && !logoutUri.isBlank())
                ? logoutUri
                : tokenUri.replaceFirst("/token$", "/logout");
        // F-01: logout endpoint không chắc xoá offline session — thu hồi refresh token qua RFC 7009 revocation
        this.revokeUri = tokenUri.replaceFirst("/token$", "/revoke");
        this.clientId = clientId;
        this.restClient = RestClient.builder().build();
    }

    public InternalAuthServiceImpl(
            UserRepository userRepository,
            KeycloakUserService keycloakUserService,
            CurrentUserService currentUserService,
            AuditLogService auditLogService,
            UserDeviceService userDeviceService,
            ObjectMapper objectMapper,
            RestClient restClient,
            String tokenUri,
            String logoutUri,
            String clientId
    ) {
        this.userRepository = userRepository;
        this.keycloakUserService = keycloakUserService;
        this.currentUserService = currentUserService;
        this.auditLogService = auditLogService;
        this.userDeviceService = userDeviceService;
        this.objectMapper = objectMapper;
        this.restClient = restClient;
        this.tokenUri = tokenUri;
        this.logoutUri = (logoutUri != null && !logoutUri.isBlank())
                ? logoutUri
                : tokenUri.replaceFirst("/token$", "/logout");
        this.revokeUri = tokenUri.replaceFirst("/token$", "/revoke");
        this.clientId = clientId;
    }

    @Autowired(required = false)
    public void setLoginSessionTrackingService(LoginSessionTrackingService loginSessionTrackingService) {
        this.loginSessionTrackingService = loginSessionTrackingService;
    }

    @Autowired(required = false)
    public void setKeycloakSessionService(KeycloakSessionService keycloakSessionService) {
        this.keycloakSessionService = keycloakSessionService;
    }

    @Autowired(required = false)
    public void setUserDeviceRepository(UserDeviceRepository userDeviceRepository) {
        this.userDeviceRepository = userDeviceRepository;
    }

    @Autowired(required = false)
    public void setDealerLogoService(DealerLogoService dealerLogoService) {
        this.dealerLogoService = dealerLogoService;
    }

    @Override
    @Transactional(noRollbackFor = {
            UnauthorizedException.class,
            ForbiddenException.class,
            BadRequestException.class,
            UserAccountExpiredException.class
    })
    public InternalLoginResponse login(InternalLoginRequest request) {
        String loginIdentifier = request.username() != null ? request.username().trim() : "";
        String device = request.device();
        String ipAddress = request.ipAddress();
        String clientInfo = formatClientInfo(device, ipAddress);

        // F-57: không có định danh máy thì không tạo phiên — kiểm TRƯỚC khi gọi Keycloak
        if (userDeviceService.isEnforced() && !StringUtils.hasText(device)) {
            throw new BadRequestException("Thiếu định danh thiết bị (device)", ErrorCodes.DEVICE_REQUIRED);
        }

        // 1. Verify user exists in application database by email (gmail) or username
        Optional<User> userOpt = userRepository.findByEmail(loginIdentifier);
        if (userOpt.isEmpty()) {
            userOpt = userRepository.findByEmail(loginIdentifier.toLowerCase());
        }
        if (userOpt.isEmpty()) {
            userOpt = userRepository.findByUsername(loginIdentifier);
        }

        if (userOpt.isEmpty()) {
            log.warn("[INTERNAL_LOGIN_REJECTED] User not found in application DB: loginIdentifier='{}'{}", loginIdentifier, clientInfo);
            if (loginSessionTrackingService != null) {
                loginSessionTrackingService.recordLoginFailure(
                        null, loginIdentifier, "CUTTING_APP", request.clientVersion(), device, ipAddress,
                        "LOGIN_FAILED", "USER_NOT_FOUND", "User not found" + clientInfo);
            }
            throw new UnauthorizedException("Invalid username or password");
        }

        User user = userOpt.get();

        // 2. Verify user is active, not deleted, and linked to Keycloak
        if (!user.isEnabled() || user.isDeleted() || user.getKeycloakUserId() == null) {
            log.warn("[INTERNAL_LOGIN_REJECTED] Inactive, deleted or unlinked user: id={}, username='{}', email='{}', enabled={}, deleted={}{}",
                    user.getId(), user.getUsername(), user.getEmail(), user.isEnabled(), user.isDeleted(), clientInfo);
            if (loginSessionTrackingService != null) {
                loginSessionTrackingService.recordLoginFailure(
                        user, user.getUsername(), "CUTTING_APP", request.clientVersion(), device, ipAddress,
                        "LOGIN_FAILED", "USER_DISABLED_OR_UNLINKED", "Inactive, deleted or unlinked user" + clientInfo);
            }
            throw new UnauthorizedException("Invalid username or password");
        }

        // 2b. Check account expiration (role == ADMIN is ignored)
        String userRoleName = (user.getRole() != null) ? user.getRole().name() : "USER";
        if (user.getRole() != Role.ADMIN && user.isExpired()) {
            log.warn("[INTERNAL_LOGIN_REJECTED_EXPIRED] User '{}' account has expired on {}{}",
                    user.getUsername(), user.getExpirationDate(), clientInfo);
            String details = String.format("targetUserId=%d, oldExpirationDate=%s, reason=ACCOUNT_EXPIRED%s",
                    user.getId(), user.getExpirationDate(), clientInfo);
            auditLogService.log(user.getUsername(), userRoleName, "USER_LOGIN_BLOCKED_EXPIRED", "User", user.getId(), details);
            if (loginSessionTrackingService != null) {
                loginSessionTrackingService.recordLoginFailure(
                        user, user.getUsername(), "CUTTING_APP", request.clientVersion(), device, ipAddress,
                        "LOGIN_BLOCKED_EXPIRED", "USER_ACCOUNT_EXPIRED", details);
            }
            throw new UserAccountExpiredException();
        }

        // 3. Delegate authentication to Keycloak token endpoint
        String keycloakUser = (user.getUsername() != null && !user.getUsername().isBlank())
                ? user.getUsername()
                : loginIdentifier;

        Map<String, Object> tokenResponse;
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "password");
            form.add("client_id", clientId);
            form.add("username", keycloakUser);
            form.add("password", PasswordUtils.trimPassword(request.password()));
            // F-01: thợ chọn ghi nhớ → xin offline token (sống theo Offline Session Idle/Max, không phải 10 giờ như refresh thường)
            if (Boolean.TRUE.equals(request.rememberMe())) {
                form.add("scope", "offline_access");
            }

            ResponseEntity<Map> response = restClient.post()
                    .uri(tokenUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .toEntity(Map.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                tokenResponse = response.getBody();
            } else {
                log.warn("[INTERNAL_LOGIN_FAILED] Non-2xx response from Keycloak for user '{}': status={}{}", keycloakUser, response.getStatusCode(), clientInfo);
                String failDetails = "Keycloak returned " + response.getStatusCode() + clientInfo;
                auditLogService.log(user.getUsername(), userRoleName, "LOGIN_FAILED", "User", user.getId(), failDetails);
                if (loginSessionTrackingService != null) {
                    loginSessionTrackingService.recordLoginFailure(
                            user, user.getUsername(), "CUTTING_APP", request.clientVersion(), device, ipAddress,
                            "LOGIN_FAILED", "BAD_CREDENTIALS", failDetails);
                }
                throw new UnauthorizedException("Invalid username or password");
            }
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == 400 || e.getStatusCode().value() == 401) {
                log.warn("[INTERNAL_LOGIN_FAILED] Invalid credentials for user '{}': {}{}", keycloakUser, e.getMessage(), clientInfo);
                String failDetails = "Invalid credentials" + clientInfo;
                auditLogService.log(user.getUsername(), userRoleName, "LOGIN_FAILED", "User", user.getId(), failDetails);
                if (loginSessionTrackingService != null) {
                    loginSessionTrackingService.recordLoginFailure(
                            user, user.getUsername(), "CUTTING_APP", request.clientVersion(), device, ipAddress,
                            "LOGIN_FAILED", "BAD_CREDENTIALS", failDetails);
                }
                throw new UnauthorizedException("Invalid username or password");
            }
            log.error("[INTERNAL_LOGIN_ERROR] Keycloak client error during login for user '{}': {}{}", keycloakUser, e.getMessage(), clientInfo);
            throw new ServiceUnavailableException("Authentication service is temporarily unavailable");
        } catch (HttpServerErrorException e) {
            log.error("[INTERNAL_LOGIN_ERROR] Keycloak server error during login for user '{}': {}{}", keycloakUser, e.getMessage(), clientInfo);
            throw new ServiceUnavailableException("Authentication service is temporarily unavailable");
        } catch (UnauthorizedException e) {
            throw e;
        } catch (Exception e) {
            // S1: Keycloak không phản hồi là 503 — trả 401 thì client hiểu là sai mật khẩu / phiên chết
            log.error("[INTERNAL_LOGIN_ERROR] Keycloak authentication service error: {}{}", e.getMessage(), clientInfo);
            throw new ServiceUnavailableException("Authentication service is temporarily unavailable");
        }

        // 4. Map user response
        Long dealerId = (user.getDealer() != null) ? user.getDealer().getId() : null;
        String dealerName = (user.getDealer() != null) ? user.getDealer().getName() : null;
        String displayName = (user.getFullName() != null && !user.getFullName().isBlank()) ? user.getFullName() : user.getUsername();
        String roleStr = (user.getRole() != null) ? user.getRole().name() : "USER";

        InternalUserResponse userResponse = new InternalUserResponse(
                user.getId(),
                user.getUsername(),
                displayName,
                dealerId,
                dealerName,
                roleStr,
                user.getExpirationDate(),
                user.isExpired(),
                user.isEnabled(),
                user.getAllocatedDays(),
                user.getRole() != Role.ADMIN && user.isAccountSupport()
        );

        String accessToken = (String) tokenResponse.get("access_token");
        String refreshToken = (String) tokenResponse.get("refresh_token");
        String tokenType = tokenResponse.containsKey("token_type") ? (String) tokenResponse.get("token_type") : "Bearer";
        Long expiresIn = tokenResponse.containsKey("expires_in") ? ((Number) tokenResponse.get("expires_in")).longValue() : 3600L;
        Long refreshExpiresIn = refreshExpiresIn(tokenResponse);

        String sessionId = TokenClaims.sessionId(accessToken);

        // 4b. F-57: gắn phiên vào máy. Đủ số máy → huỷ ngay phiên Keycloak vừa tạo rồi báo SESSION_LIMIT
        if (userDeviceService.isEnforced()) {
            if (sessionId == null) {
                keycloakLogoutQuietly(refreshToken, clientInfo);
                log.error("[INTERNAL_LOGIN_ERROR] Keycloak token has no sid claim for user '{}'{}", user.getUsername(), clientInfo);
                throw new ServiceUnavailableException("Authentication service returned an unexpected token");
            }
            try {
                userDeviceService.bindOnLogin(user,
                        new UserDeviceService.DeviceContext(device.trim(), request.deviceLabel(), request.platform(), ipAddress, request.clientVersion()),
                        sessionId);
            } catch (ForbiddenException e) {
                keycloakLogoutQuietly(refreshToken, clientInfo);
                throw e;
            }
        }

        // 5. Update last_login_at (UTC) + last_seen_at AFTER all checks & device binding succeed
        Long deviceRegId = null;
        String resolvedDeviceName = request.deviceLabel();
        if (userDeviceRepository != null && StringUtils.hasText(device)) {
            Optional<UserDevice> devOpt = userDeviceRepository.findByUserIdAndDeviceId(user.getId(), device.trim());
            if (devOpt.isPresent()) {
                deviceRegId = devOpt.get().getId();
                if (StringUtils.hasText(devOpt.get().getDeviceName())) {
                    resolvedDeviceName = devOpt.get().getDeviceName();
                }
            }
        }

        String loginDetails = "Client máy cắt đăng nhập thành công: " + (user.getEmail() != null ? user.getEmail() : user.getUsername()) + clientInfo;
        if (loginSessionTrackingService != null) {
            loginSessionTrackingService.recordLoginSuccess(
                    user,
                    "CUTTING_APP",
                    request.clientVersion(),
                    StringUtils.hasText(device) ? device.trim() : null,
                    deviceRegId,
                    resolvedDeviceName,
                    sessionId,
                    ipAddress,
                    loginDetails
            );
        } else {
            LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
            userRepository.updateLastLoginAtIfNewer(user.getId(), nowUtc);
            userRepository.updateLastSeenAtIfNewer(user.getId(), nowUtc);
            if (user.getLastLoginAt() == null || user.getLastLoginAt().isBefore(nowUtc)) {
                user.setLastLoginAt(nowUtc);
            }
            if (user.getLastSeenAt() == null || user.getLastSeenAt().isBefore(nowUtc)) {
                user.setLastSeenAt(nowUtc);
            }
        }

        if (keycloakSessionService != null) {
            keycloakSessionService.evictCache();
        }

        // 6. Audit log successful login
        auditLogService.log(user.getUsername(), roleStr, "LOGIN_SUCCESS", "User", user.getId(), loginDetails);

        log.info("[INTERNAL_LOGIN_SUCCESS] User '{}' (email='{}', id={}, dealerId={}) successfully logged in via Client app{}",
                user.getUsername(), user.getEmail(), user.getId(), dealerId, clientInfo);

        InternalDealerBrandingSummary dealerSummary = dealerLogoService != null
                ? dealerLogoService.buildDealerBrandingSummary(user.getDealer())
                : null;
        return new InternalLoginResponse(accessToken, refreshToken, tokenType, expiresIn, refreshExpiresIn, userResponse, dealerSummary);
    }

    @Override
    @Transactional
    public InternalLoginResponse refreshToken(InternalRefreshTokenRequest request) {
        if (request == null || request.refreshToken() == null || request.refreshToken().isBlank()) {
            throw new BadRequestException("Refresh token cannot be blank");
        }

        String device = request.device();
        String ipAddress = request.ipAddress();
        String clientInfo = formatClientInfo(device, ipAddress);

        // F-57: phiên phải còn gắn với đúng máy này — kiểm TRƯỚC khi xin token mới
        if (userDeviceService.isEnforced()) {
            if (!StringUtils.hasText(device)) {
                throw new BadRequestException("Thiếu định danh thiết bị (device)", ErrorCodes.DEVICE_REQUIRED);
            }
            try {
                userDeviceService.verifyOnRefresh(device.trim(), TokenClaims.sessionId(request.refreshToken()));
            } catch (UnauthorizedException e) {
                keycloakLogoutQuietly(request.refreshToken().trim(), clientInfo);
                throw e;
            }
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "refresh_token");
        form.add("client_id", clientId);
        form.add("refresh_token", request.refreshToken().trim());

        Map<String, Object> tokenResponse;
        try {
            ResponseEntity<Map> response = restClient.post()
                    .uri(tokenUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .toEntity(Map.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                tokenResponse = response.getBody();
            } else {
                log.warn("[INTERNAL_REFRESH_TOKEN_FAILED] Keycloak returned status: {}{}", response.getStatusCode(), clientInfo);
                throw new UnauthorizedException("Invalid or expired refresh token", ErrorCodes.REFRESH_EXPIRED);
            }
        } catch (HttpClientErrorException e) {
            // PCU-6: Keycloak từ chối grant refresh_token (hết hạn, đã thu hồi, reuse) = phiên chết hẳn
            log.warn("[INTERNAL_REFRESH_TOKEN_FAILED] Refresh token rejected by Keycloak: {}{}", e.getMessage(), clientInfo);
            throw new UnauthorizedException("Invalid or expired refresh token", ErrorCodes.REFRESH_EXPIRED);
        } catch (UnauthorizedException e) {
            throw e;
        } catch (Exception e) {
            log.error("[INTERNAL_REFRESH_TOKEN_ERROR] Error connecting to Keycloak token endpoint: {}{}", e.getMessage(), clientInfo);
            throw new ServiceUnavailableException("Authentication service is temporarily unavailable");
        }

        String accessToken = (String) tokenResponse.get("access_token");
        String newRefreshToken = (String) tokenResponse.getOrDefault("refresh_token", request.refreshToken());
        String tokenType = tokenResponse.containsKey("token_type") ? (String) tokenResponse.get("token_type") : "Bearer";
        Long expiresIn = tokenResponse.containsKey("expires_in") ? ((Number) tokenResponse.get("expires_in")).longValue() : 3600L;
        Long refreshExpiresIn = refreshExpiresIn(tokenResponse);

        // Extract user from access token payload (never updates lastLoginAt on refresh!)
        User user = extractAndValidateUser(accessToken);
        if (loginSessionTrackingService != null) {
            loginSessionTrackingService.touchUserHeartbeat(user, "CUTTING_APP", ipAddress);
        } else {
            userRepository.updateLastSeenAtIfNewer(user.getId(), LocalDateTime.now(ZoneOffset.UTC));
        }

        Long dealerId = (user.getDealer() != null) ? user.getDealer().getId() : null;
        String dealerName = (user.getDealer() != null) ? user.getDealer().getName() : null;
        String displayName = (user.getFullName() != null && !user.getFullName().isBlank()) ? user.getFullName() : user.getUsername();
        String roleStr = (user.getRole() != null) ? user.getRole().name() : "USER";

        InternalUserResponse userResponse = new InternalUserResponse(
                user.getId(),
                user.getUsername(),
                displayName,
                dealerId,
                dealerName,
                roleStr,
                user.getExpirationDate(),
                user.isExpired(),
                user.isEnabled(),
                user.getAllocatedDays(),
                user.getRole() != Role.ADMIN && user.isAccountSupport()
        );

        auditLogService.log(user.getUsername(), roleStr, "TOKEN_REFRESH", "User", user.getId(),
                "Client máy cắt làm mới token thành công: " + (user.getEmail() != null ? user.getEmail() : user.getUsername()) + clientInfo);

        log.info("[INTERNAL_REFRESH_TOKEN_SUCCESS] Token refreshed for user '{}' (id={}, dealerId={}){}",
                user.getUsername(), user.getId(), dealerId, clientInfo);

        InternalDealerBrandingSummary dealerSummary = dealerLogoService != null
                ? dealerLogoService.buildDealerBrandingSummary(user.getDealer())
                : null;
        return new InternalLoginResponse(accessToken, newRefreshToken, tokenType, expiresIn, refreshExpiresIn, userResponse, dealerSummary);
    }

    @Override
    @Transactional
    public InternalLogoutResponse logout(InternalLogoutRequest request) {
        String refreshToken = (request != null && request.refreshToken() != null) ? request.refreshToken().trim() : null;
        String clientInfo = (request != null) ? formatClientInfo(request.device(), request.ipAddress()) : "";
        String deviceId = (request != null && StringUtils.hasText(request.device())) ? request.device().trim() : null;
        String ipAddress = (request != null && StringUtils.hasText(request.ipAddress())) ? request.ipAddress().trim() : null;
        String clientVersion = request != null ? request.clientVersion() : null;

        String username = "anonymous";
        String roleStr = "USER";
        Long userId = null;
        User resolvedUser = null;

        // 1. Check if caller has an active JWT bearer token
        Optional<Jwt> currentJwtOpt = currentUserService.getCurrentJwt();
        if (currentJwtOpt.isPresent()) {
            Jwt jwt = currentJwtOpt.get();
            username = jwt.getClaimAsString("preferred_username");
            if (username == null || username.isBlank()) {
                username = jwt.getSubject();
            }
            try {
                resolvedUser = currentUserService.getCurrentUser();
                userId = resolvedUser.getId();
                roleStr = resolvedUser.getRole() != null ? resolvedUser.getRole().name() : "USER";
            } catch (Exception ignored) {
            }
        }

        String sessionId = currentJwtOpt.map(jwt -> jwt.getClaimAsString("sid"))
                .orElseGet(() -> TokenClaims.sessionId(refreshToken));

        // Capture device metadata BEFORE releaseSession clears keycloakSessionId
        Long deviceRegId = null;
        String deviceName = null;
        if (userDeviceRepository != null && StringUtils.hasText(sessionId)) {
            Optional<UserDevice> devOpt = userDeviceRepository.findByKeycloakSessionId(sessionId);
            if (devOpt.isPresent()) {
                UserDevice d = devOpt.get();
                deviceRegId = d.getId();
                deviceName = d.getDeviceName();
                if (deviceId == null) {
                    deviceId = d.getDeviceId();
                }
                if (resolvedUser == null && d.getUser() != null) {
                    resolvedUser = d.getUser();
                    userId = resolvedUser.getId();
                    username = resolvedUser.getUsername();
                    roleStr = resolvedUser.getRole() != null ? resolvedUser.getRole().name() : "USER";
                }
            }
        }

        // F-57: máy vẫn giữ chỗ, chỉ bỏ liên kết với phiên sắp chấm dứt
        userDeviceService.releaseSession(sessionId);

        // 2. Thu hồi refresh token qua revocation endpoint (RFC 7009) + xoá session trên Keycloak nếu có sid
        if (refreshToken != null && !refreshToken.isBlank()) {
            try {
                MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
                form.add("client_id", clientId);
                form.add("token", refreshToken);
                form.add("token_type_hint", "refresh_token");

                ResponseEntity<Void> response = restClient.post()
                        .uri(revokeUri)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(form)
                        .retrieve()
                        .toBodilessEntity();

                log.info("[INTERNAL_LOGOUT_KEYCLOAK] Keycloak revoke endpoint responded with status {}{}", response.getStatusCode(), clientInfo);
            } catch (HttpClientErrorException e) {
                log.warn("[INTERNAL_LOGOUT_KEYCLOAK] Keycloak token already invalid or expired during logout: {}{}", e.getMessage(), clientInfo);
            } catch (Exception e) {
                log.error("[INTERNAL_LOGOUT_ERROR] Error during Keycloak revoke call: {}{}", e.getMessage(), clientInfo);
            }

            // If user wasn't resolved from Bearer token, attempt extraction from refresh token payload
            if (resolvedUser == null) {
                try {
                    String[] parts = refreshToken.split("\\.");
                    if (parts.length >= 2) {
                        String payloadJson = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
                        JsonNode payload = objectMapper.readTree(payloadJson);
                        String sub = payload.path("sub").asText(null);
                        String prefUser = payload.path("preferred_username").asText(sub);
                        if (prefUser != null) {
                            username = prefUser;
                        }
                        if (sub != null) {
                            Optional<User> subUser = userRepository.findByKeycloakUserId(sub);
                            if (subUser.isPresent()) {
                                resolvedUser = subUser.get();
                                userId = resolvedUser.getId();
                                username = resolvedUser.getUsername();
                                roleStr = resolvedUser.getRole() != null ? resolvedUser.getRole().name() : "USER";
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }

        if (StringUtils.hasText(sessionId)) {
            keycloakUserService.deleteSession(sessionId);
        }
        if (keycloakSessionService != null) {
            keycloakSessionService.evictCache();
        }

        if (resolvedUser != null && userDeviceRepository != null && deviceRegId == null && StringUtils.hasText(deviceId)) {
            Optional<UserDevice> devOpt = userDeviceRepository.findByUserIdAndDeviceId(resolvedUser.getId(), deviceId);
            if (devOpt.isPresent()) {
                deviceRegId = devOpt.get().getId();
                deviceName = devOpt.get().getDeviceName();
            }
        }

        String logoutDetails = "Client máy cắt đăng xuất thành công: " + username + clientInfo;
        if (loginSessionTrackingService != null) {
            loginSessionTrackingService.recordLogout(
                    resolvedUser,
                    username,
                    roleStr,
                    "CUTTING_APP",
                    clientVersion,
                    deviceId,
                    deviceRegId,
                    deviceName,
                    sessionId,
                    ipAddress,
                    logoutDetails
            );
        } else if (resolvedUser != null) {
            LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
            userRepository.updateLastLogoutAtIfNewer(resolvedUser.getId(), nowUtc);
            if (resolvedUser.getLastLogoutAt() == null || resolvedUser.getLastLogoutAt().isBefore(nowUtc)) {
                resolvedUser.setLastLogoutAt(nowUtc);
            }
        }

        if (userId != null) {
            auditLogService.log(username, roleStr, "LOGOUT", "User", userId, logoutDetails);
        }

        log.info("[INTERNAL_LOGOUT_SUCCESS] User '{}' logged out successfully{}", username, clientInfo);

        return new InternalLogoutResponse(true, "Logged out successfully");
    }

    @Override
    @Transactional
    public InternalChangePasswordResponse changePassword(InternalChangePasswordRequest request) {
        String clientInfo = (request != null) ? formatClientInfo(request.device(), request.ipAddress()) : "";

        // 1. Validate request inputs
        String currentPassword = PasswordUtils.trimPassword(request.currentPassword());
        String newPassword = PasswordUtils.trimPassword(request.newPassword());
        String confirmPassword = PasswordUtils.trimPassword(request.confirmPassword());

        if (currentPassword == null || currentPassword.isBlank()) {
            throw new BadRequestException("Current password is required");
        }
        if (newPassword == null || newPassword.isBlank()) {
            throw new BadRequestException("New password is required");
        }
        if (confirmPassword == null || confirmPassword.isBlank()) {
            throw new BadRequestException("Confirm password is required");
        }
        if (!newPassword.equals(confirmPassword)) {
            throw new BadRequestException("Confirm password does not match new password");
        }
        if (newPassword.equals(currentPassword)) {
            throw new BadRequestException("New password must be different from current password");
        }

        // 2. Identify currently authenticated user and enforce Role-Based Password Policy
        User currentUser = currentUserService.getCurrentUser();
        String username = currentUser.getUsername();
        Role targetRole = currentUser.getRole() != null ? currentUser.getRole() : Role.USER;
        passwordPolicyService.validatePassword(newPassword, targetRole, username, "newPassword");
        String keycloakUserId = currentUser.getKeycloakUserId();

        if (keycloakUserId == null || keycloakUserId.isBlank()) {
            log.error("[INTERNAL_CHANGE_PASSWORD_ERROR] User '{}' has no Keycloak user ID{}", username, clientInfo);
            throw new BadRequestException("User account is not properly linked with authentication service");
        }

        // 3. Verify current password by authenticating against Keycloak token endpoint
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "password");
            form.add("client_id", clientId);
            form.add("username", username);
            form.add("password", currentPassword);

            ResponseEntity<Map> response = restClient.post()
                    .uri(tokenUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .toEntity(Map.class);

            if (!response.getStatusCode().is2xxSuccessful()) {
                log.warn("[INTERNAL_CHANGE_PASSWORD_REJECTED] Current password verification failed for user '{}'{}", username, clientInfo);
                throw new BadRequestException("Current password is incorrect");
            }
        } catch (HttpClientErrorException e) {
            log.warn("[INTERNAL_CHANGE_PASSWORD_REJECTED] Current password is incorrect for user '{}'{}", username, clientInfo);
            throw new BadRequestException("Current password is incorrect");
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            log.error("[INTERNAL_CHANGE_PASSWORD_ERROR] Error verifying current password for user '{}': {}{}", username, e.getMessage(), clientInfo);
            throw new ServiceUnavailableException("Authentication service is temporarily unavailable");
        }

        // 4. Update password via Keycloak admin service
        keycloakUserService.resetPassword(keycloakUserId, newPassword);

        // 4b. F-01: mật khẩu đã lộ → thu hồi mọi phiên khác của user (kể cả offline token trên máy ghi nhớ).
        try {
            String currentSid = currentUserService.getCurrentJwt()
                    .map(jwt -> jwt.getClaimAsString("sid"))
                    .orElse(null);
            userDeviceService.revokeOtherSessions(currentUser, currentSid);
        } catch (Exception e) {
            log.error("[INTERNAL_CHANGE_PASSWORD_ERROR] Could not revoke other sessions for user '{}': {}{}", username, e.getMessage(), clientInfo);
        }

        // 5. Audit log
        auditLogService.log(
                username,
                currentUser.getRole().name(),
                "PASSWORD_CHANGED",
                "User",
                currentUser.getId(),
                "Client máy cắt đổi mật khẩu thành công" + clientInfo
        );

        log.info("[INTERNAL_PASSWORD_CHANGED] Successfully changed password for user '{}'{}", username, clientInfo);

        return new InternalChangePasswordResponse(true, "Password changed successfully");
    }

    private User extractAndValidateUser(String accessToken) {
        String username = null;
        String sub = null;
        try {
            String[] parts = accessToken.split("\\.");
            if (parts.length >= 2) {
                String payloadJson = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
                JsonNode payload = objectMapper.readTree(payloadJson);
                sub = payload.path("sub").asText(null);
                username = payload.path("preferred_username").asText(sub);
            }
        } catch (Exception e) {
            log.warn("[INTERNAL_EXTRACT_USER_WARN] Could not parse access token payload: {}", e.getMessage());
        }

        Optional<User> userOpt = Optional.empty();
        if (sub != null && !sub.isBlank()) {
            userOpt = userRepository.findByKeycloakUserId(sub);
        }
        if (userOpt.isEmpty() && username != null && !username.isBlank()) {
            userOpt = userRepository.findByUsername(username);
            if (userOpt.isEmpty()) {
                userOpt = userRepository.findByEmail(username);
            }
        }

        if (userOpt.isEmpty()) {
            log.warn("[INTERNAL_REFRESH_TOKEN_REJECTED] User not found in application DB: sub='{}', username='{}'", sub, username);
            throw new UnauthorizedException("User account not found");
        }

        User user = userOpt.get();
        if (!user.isEnabled() || user.isDeleted()) {
            log.warn("[INTERNAL_REFRESH_TOKEN_REJECTED] User is inactive or deleted: id={}, username='{}'", user.getId(), user.getUsername());
            throw new UnauthorizedException("User account is inactive or disabled");
        }

        if (user.getRole() != Role.ADMIN && user.isExpired()) {
            log.warn("[INTERNAL_REFRESH_TOKEN_REJECTED_EXPIRED] User '{}' account has expired on {}",
                    user.getUsername(), user.getExpirationDate());
            throw new UserAccountExpiredException();
        }

        return user;
    }

    /** {@code refresh_expires_in} của Keycloak: hạn tuyệt đối của refresh token; 0/thiếu = không hạn tuyệt đối (offline token). */
    private static Long refreshExpiresIn(Map<String, Object> tokenResponse) {
        Object v = tokenResponse.get("refresh_expires_in");
        return (v instanceof Number) ? ((Number) v).longValue() : 0L;
    }

    /** Chấm dứt phiên Keycloak bằng refresh token — lỗi chỉ ghi log (phiên sẽ tự hết hạn). */
    private void keycloakLogoutQuietly(String refreshToken, String clientInfo) {
        if (!StringUtils.hasText(refreshToken)) {
            return;
        }
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("client_id", clientId);
            form.add("token", refreshToken);
            form.add("token_type_hint", "refresh_token");
            restClient.post()
                    .uri(revokeUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("[INTERNAL_LOGOUT_KEYCLOAK] Could not revoke Keycloak session: {}{}", e.getMessage(), clientInfo);
        }
    }

    private String formatClientInfo(String device, String ipAddress) {
        StringBuilder sb = new StringBuilder();
        if (StringUtils.hasText(device)) {
            sb.append("Thiết bị: ").append(device.trim());
        }
        if (StringUtils.hasText(ipAddress)) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append("IP: ").append(ipAddress.trim());
        }
        return sb.length() > 0 ? " [" + sb + "]" : "";
    }
}
