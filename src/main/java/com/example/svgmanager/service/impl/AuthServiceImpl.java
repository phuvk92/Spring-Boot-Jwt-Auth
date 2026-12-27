package com.example.svgmanager.service.impl;

import com.example.svgmanager.util.PasswordUtils;

import com.example.svgmanager.dto.request.ChangePasswordRequest;
import com.example.svgmanager.dto.request.LoginRequest;
import com.example.svgmanager.dto.request.LogoutRequest;
import com.example.svgmanager.dto.request.RefreshTokenRequest;
import com.example.svgmanager.dto.request.UpdateProfileRequest;
import com.example.svgmanager.dto.response.AuthResponse;
import com.example.svgmanager.dto.response.MessageResponse;
import com.example.svgmanager.dto.response.UserResponse;
import com.example.svgmanager.dto.response.UserSummaryResponse;
import com.example.svgmanager.entity.Role;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.exception.BadRequestException;
import com.example.svgmanager.exception.ErrorCodes;
import com.example.svgmanager.exception.ForbiddenException;
import com.example.svgmanager.exception.ServiceUnavailableException;
import com.example.svgmanager.exception.UnauthorizedException;
import com.example.svgmanager.exception.UserAccountExpiredException;
import com.example.svgmanager.mapper.UserMapper;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.security.CurrentUserService;
import com.example.svgmanager.service.AuditLogService;
import com.example.svgmanager.service.AuthService;
import com.example.svgmanager.service.KeycloakSessionService;
import com.example.svgmanager.service.KeycloakUserService;
import com.example.svgmanager.service.LoginSessionTrackingService;
import com.example.svgmanager.service.PasswordPolicyService;
import com.example.svgmanager.util.KeycloakErrorParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class AuthServiceImpl implements AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);

    @Value("${app.keycloak.token-uri:${KEYCLOAK_TOKEN_URI:http://localhost:8180/realms/cutting/protocol/openid-connect/token}}")
    private String tokenUri;

    @Value("${app.keycloak.client-id:${KEYCLOAK_CLIENT_ID:cutting-manager-web}}")
    private String clientId;

    @Value("${app.keycloak.admin-url:${KEYCLOAK_ADMIN_URL:}}")
    private String adminUrl;

    @Value("${app.keycloak.admin-username:${KEYCLOAK_ADMIN_USERNAME:admin}}")
    private String adminUsername;

    @Value("${app.keycloak.admin-password:${KEYCLOAK_ADMIN_PASSWORD:admin}}")
    private String adminPassword;

    @Value("${app.keycloak.realm:${KEYCLOAK_REALM:cutting}}")
    private String realm;

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final CurrentUserService currentUserService;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final AuditLogService auditLogService;

    private LoginSessionTrackingService loginSessionTrackingService;
    private KeycloakSessionService keycloakSessionService;
    private KeycloakUserService keycloakUserService;
    private PasswordPolicyService passwordPolicyService = new PasswordPolicyServiceImpl();

    @Autowired(required = false)
    public void setPasswordPolicyService(PasswordPolicyService passwordPolicyService) {
        if (passwordPolicyService != null) {
            this.passwordPolicyService = passwordPolicyService;
        }
    }

    public AuthServiceImpl(
            UserRepository userRepository,
            UserMapper userMapper,
            CurrentUserService currentUserService,
            ObjectMapper objectMapper
    ) {
        this(userRepository, userMapper, currentUserService, objectMapper, RestClient.builder().build(), null);
    }

    @Autowired
    public AuthServiceImpl(
            UserRepository userRepository,
            UserMapper userMapper,
            CurrentUserService currentUserService,
            ObjectMapper objectMapper,
            @Autowired(required = false) AuditLogService auditLogService
    ) {
        this(userRepository, userMapper, currentUserService, objectMapper, RestClient.builder().build(), auditLogService);
    }

    public AuthServiceImpl(
            UserRepository userRepository,
            UserMapper userMapper,
            CurrentUserService currentUserService,
            ObjectMapper objectMapper,
            RestClient restClient
    ) {
        this(userRepository, userMapper, currentUserService, objectMapper, restClient, null);
    }

    public AuthServiceImpl(
            UserRepository userRepository,
            UserMapper userMapper,
            CurrentUserService currentUserService,
            ObjectMapper objectMapper,
            RestClient restClient,
            AuditLogService auditLogService
    ) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.currentUserService = currentUserService;
        this.objectMapper = objectMapper;
        this.restClient = restClient;
        this.auditLogService = auditLogService;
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
    public void setKeycloakUserService(KeycloakUserService keycloakUserService) {
        this.keycloakUserService = keycloakUserService;
    }

    @Override
    @Transactional(noRollbackFor = {
            UnauthorizedException.class,
            ForbiddenException.class,
            BadRequestException.class,
            UserAccountExpiredException.class
    })
    public AuthResponse login(LoginRequest request) {
        return login(request, null);
    }

    @Override
    @Transactional(noRollbackFor = {
            UnauthorizedException.class,
            ForbiddenException.class,
            BadRequestException.class,
            UserAccountExpiredException.class
    })
    public AuthResponse login(LoginRequest request, String clientIp) {
        log.info("Attempting login for user: {}", request.getUsername());

        String loginIdentifier = request.getUsername() != null ? request.getUsername().trim() : "";
        Optional<User> userOpt = userRepository.findByUsername(loginIdentifier);
        if (userOpt.isEmpty()) {
            userOpt = userRepository.findByEmail(loginIdentifier.toLowerCase());
        }
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            if (user.getRole() != Role.ADMIN && user.isExpired()) {
                log.warn("[LOGIN_REJECTED_EXPIRED] User '{}' account has expired on {}", user.getUsername(), user.getExpirationDate());
                String details = String.format("targetUserId=%d, oldExpirationDate=%s, reason=ACCOUNT_EXPIRED",
                        user.getId(), user.getExpirationDate());
                if (auditLogService != null) {
                    auditLogService.log(user.getUsername(), user.getRole().name(), "USER_LOGIN_BLOCKED_EXPIRED", "User", user.getId(), details);
                }
                if (loginSessionTrackingService != null) {
                    loginSessionTrackingService.recordLoginFailure(
                            user, user.getUsername(), "WEB", null, null, clientIp,
                            "LOGIN_BLOCKED_EXPIRED", "USER_ACCOUNT_EXPIRED", details);
                }
                throw new UserAccountExpiredException();
            }
        }

        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("grant_type", "password");
        formData.add("client_id", clientId);
        formData.add("username", request.getUsername());
        formData.add("password", PasswordUtils.trimPassword(request.getPassword()));

        try {
            return exchangeToken(formData, true, clientIp);
        } catch (UnauthorizedException e) {
            if (loginSessionTrackingService != null) {
                loginSessionTrackingService.recordLoginFailure(
                        userOpt.orElse(null), loginIdentifier, "WEB", null, null, clientIp,
                        "LOGIN_FAILED", e.getCode() != null ? e.getCode() : "BAD_CREDENTIALS",
                        "Web login failed: " + e.getMessage());
            }
            throw e;
        }
    }

    @Override
    @Transactional
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        if (request.getRefreshToken() == null || request.getRefreshToken().isBlank()) {
            throw new BadRequestException("Refresh token cannot be blank");
        }

        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("grant_type", "refresh_token");
        formData.add("client_id", clientId);
        formData.add("refresh_token", request.getRefreshToken());

        // Never update lastLoginAt on refresh_token grant
        return exchangeToken(formData, false, null);
    }

    @Override
    @Transactional
    public MessageResponse logout(LogoutRequest request, String clientIp) {
        String refreshToken = (request != null && StringUtils.hasText(request.refreshToken()))
                ? request.refreshToken().trim()
                : null;
        String clientType = (request != null && StringUtils.hasText(request.clientType()))
                ? request.clientType().trim().toUpperCase()
                : "WEB";
        String clientVersion = request != null ? request.clientVersion() : null;

        String sid = null;
        String sub = null;
        String username = null;
        User user = null;

        Optional<Jwt> jwtOpt = currentUserService.getCurrentJwt();
        if (jwtOpt.isPresent()) {
            Jwt jwt = jwtOpt.get();
            sid = jwt.getClaimAsString("sid");
            sub = jwt.getSubject();
            username = jwt.getClaimAsString("preferred_username");
            try {
                user = currentUserService.getCurrentUser();
            } catch (Exception ignored) {
            }
        }

        if (refreshToken != null) {
            JsonNode claims = parseJwtPayload(refreshToken);
            if (claims != null) {
                if (!StringUtils.hasText(sid)) {
                    sid = claims.path("sid").asText(null);
                }
                if (!StringUtils.hasText(sub)) {
                    sub = claims.path("sub").asText(null);
                }
                if (!StringUtils.hasText(username)) {
                    username = claims.path("preferred_username").asText(null);
                }
            }
            endKeycloakSessionQuietly(refreshToken);
            revokeKeycloakTokenQuietly(refreshToken);
        }

        if (user == null) {
            if (StringUtils.hasText(sub)) {
                user = userRepository.findByKeycloakUserId(sub).orElse(null);
            }
            if (user == null && StringUtils.hasText(username)) {
                user = userRepository.findByUsername(username).orElse(null);
            }
        }

        if (StringUtils.hasText(sid) && keycloakUserService != null) {
            keycloakUserService.deleteSession(sid);
        }

        if (keycloakSessionService != null) {
            keycloakSessionService.evictCache();
        }

        String effectiveUsername = user != null ? user.getUsername() : (StringUtils.hasText(username) ? username : "anonymous");
        String effectiveRole = (user != null && user.getRole() != null) ? user.getRole().name() : null;

        if (loginSessionTrackingService != null) {
            loginSessionTrackingService.recordLogout(
                    user,
                    effectiveUsername,
                    effectiveRole,
                    clientType,
                    clientVersion,
                    null,
                    null,
                    null,
                    sid,
                    clientIp,
                    "Web portal logout"
            );
        } else if (user != null) {
            LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
            user.setLastLogoutAt(nowUtc);
            userRepository.save(user);
        }

        if (auditLogService != null && user != null) {
            auditLogService.log(effectiveUsername, effectiveRole != null ? effectiveRole : "ADMIN",
                    "LOGOUT", "User", user.getId(), "Đăng xuất Web Portal");
        }

        return MessageResponse.of("Logged out successfully");
    }

    private AuthResponse exchangeToken(MultiValueMap<String, String> formData, boolean updateLastLogin, String clientIp) {
        try {
            log.info("Requesting Keycloak token from {}", tokenUri);
            ResponseEntity<Map> response = restClient.post()
                    .uri(tokenUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(formData)
                    .retrieve()
                    .toEntity(Map.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                Map<String, Object> body = response.getBody();
                String accessToken = (String) body.get("access_token");
                String refreshToken = (String) body.get("refresh_token");
                String tokenType = (String) body.getOrDefault("token_type", "Bearer");
                Number expiresInNum = (Number) body.getOrDefault("expires_in", 3600);
                Long expiresIn = expiresInNum.longValue();

                JsonNode payload = parseJwtPayload(accessToken);
                String sid = payload != null ? payload.path("sid").asText(null) : null;
                User syncedUser = resolveOrSyncUser(payload);

                // Validate expiration & Web role restriction BEFORE recording login / updating lastLoginAt
                if (syncedUser != null && syncedUser.getRole() != Role.ADMIN && syncedUser.isExpired()) {
                    endKeycloakSessionQuietly(refreshToken);
                    log.warn("[LOGIN_REJECTED_EXPIRED] User '{}' account has expired on {}", syncedUser.getUsername(), syncedUser.getExpirationDate());
                    String details = String.format("targetUserId=%d, oldExpirationDate=%s, reason=ACCOUNT_EXPIRED",
                            syncedUser.getId(), syncedUser.getExpirationDate());
                    if (auditLogService != null) {
                        auditLogService.log(syncedUser.getUsername(), syncedUser.getRole().name(),
                                "USER_LOGIN_BLOCKED_EXPIRED", "User", syncedUser.getId(), details);
                    }
                    if (loginSessionTrackingService != null) {
                        loginSessionTrackingService.recordLoginFailure(
                                syncedUser, syncedUser.getUsername(), "WEB", null, null, clientIp,
                                "LOGIN_BLOCKED_EXPIRED", "USER_ACCOUNT_EXPIRED", details);
                    }
                    throw new UserAccountExpiredException();
                }

                // F-57 (Q1 chốt 28/09): thợ chỉ dùng phần mềm cắt — nơi phiên bị giới hạn theo máy.
                if (syncedUser != null && syncedUser.getRole() == Role.USER) {
                    endKeycloakSessionQuietly(refreshToken);
                    log.warn("[WEB_LOGIN_REJECTED] USER '{}' tried to sign in to the admin web", syncedUser.getUsername());
                    if (loginSessionTrackingService != null) {
                        loginSessionTrackingService.recordLoginFailure(
                                syncedUser, syncedUser.getUsername(), "WEB", null, null, clientIp,
                                "LOGIN_WEB_FORBIDDEN", ErrorCodes.USER_WEB_LOGIN_FORBIDDEN,
                                "Tài khoản thợ bị từ chối đăng nhập Web Portal");
                    }
                    throw new ForbiddenException("Tài khoản thợ chỉ dùng trong phần mềm cắt.",
                            ErrorCodes.USER_WEB_LOGIN_FORBIDDEN);
                }

                if (syncedUser != null) {
                    if (updateLastLogin) {
                        if (loginSessionTrackingService != null) {
                            loginSessionTrackingService.recordLoginSuccess(
                                    syncedUser, "WEB", null, null, null, null, sid, clientIp, "Web Portal login");
                        } else {
                            LocalDateTime nowUtc = LocalDateTime.now(ZoneOffset.UTC);
                            syncedUser.setLastLoginAt(nowUtc);
                            syncedUser.setLastSeenAt(nowUtc);
                            syncedUser = userRepository.save(syncedUser);
                        }
                        if (keycloakSessionService != null) {
                            keycloakSessionService.evictCache();
                        }
                    } else if (loginSessionTrackingService != null) {
                        loginSessionTrackingService.touchUserHeartbeat(syncedUser, "WEB", clientIp);
                    }
                }

                UserSummaryResponse summary = syncedUser != null ? userMapper.toUserSummaryResponse(syncedUser) : null;

                return AuthResponse.builder()
                        .accessToken(accessToken)
                        .refreshToken(refreshToken)
                        .tokenType(tokenType)
                        .expiresIn(expiresIn)
                        .user(summary)
                        .build();
            }

            throw new UnauthorizedException("Invalid credentials or authentication failed");
        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.BadRequest e) {
            log.warn("Keycloak authentication rejected: {}", e.getMessage());
            throw new UnauthorizedException("Invalid username or password", "BAD_CREDENTIALS");
        } catch (UnauthorizedException | ForbiddenException e) {
            throw e;
        } catch (Exception e) {
            // S1: Keycloak không phản hồi là 503. Chi tiết (địa chỉ nội bộ) chỉ ghi log, không trả ra ngoài.
            log.error("Failed to authenticate with Keycloak at {}: {}", tokenUri, e.getMessage());
            throw new ServiceUnavailableException("Authentication service is temporarily unavailable");
        }
    }

    private void endKeycloakSessionQuietly(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("client_id", clientId);
            form.add("refresh_token", refreshToken);
            restClient.post()
                    .uri(tokenUri.replaceFirst("/token$", "/logout"))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("Could not end Keycloak session: {}", e.getMessage());
        }
    }

    private void revokeKeycloakTokenQuietly(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("client_id", clientId);
            form.add("token", refreshToken);
            form.add("token_type_hint", "refresh_token");
            restClient.post()
                    .uri(tokenUri.replaceFirst("/token$", "/revoke"))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.debug("Could not revoke Keycloak token: {}", e.getMessage());
        }
    }

    private JsonNode parseJwtPayload(String jwt) {
        try {
            if (!StringUtils.hasText(jwt)) {
                return null;
            }
            String[] parts = jwt.split("\\.");
            if (parts.length < 2) {
                return null;
            }
            String payloadJson = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
            return objectMapper.readTree(payloadJson);
        } catch (Exception e) {
            return null;
        }
    }

    private User resolveOrSyncUser(JsonNode payload) {
        if (payload == null) {
            return null;
        }
        try {
            String sub = payload.path("sub").asText();
            String username = payload.path("preferred_username").asText(sub);
            String email = payload.path("email").asText(username + "@keycloak.local");

            Role role = Role.USER;
            JsonNode realmRoles = payload.path("realm_access").path("roles");
            if (realmRoles.isArray()) {
                for (JsonNode r : realmRoles) {
                    String roleName = r.asText();
                    if ("ADMIN".equalsIgnoreCase(roleName)) {
                        role = Role.ADMIN;
                        break;
                    } else if ("AGENT".equalsIgnoreCase(roleName)) {
                        role = Role.AGENT;
                    }
                }
            }

            User user = userRepository.findByKeycloakUserId(sub).orElse(null);
            if (user == null) {
                user = userRepository.findByUsername(username).orElse(null);
                if (user != null) {
                    user.setKeycloakUserId(sub);
                    user.setRole(role);
                    user = userRepository.save(user);
                } else {
                    user = User.builder()
                            .keycloakUserId(sub)
                            .username(username)
                            .email(email)
                            .role(role)
                            .enabled(true)
                            .build();
                    user = userRepository.save(user);
                }
            } else if (user.getRole() != role) {
                user.setRole(role);
                user = userRepository.save(user);
            }
            return user;
        } catch (Exception e) {
            log.warn("Failed to parse user claims from token: {}", e.getMessage());
            return null;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentUser() {
        User user = currentUserService.getCurrentUser();
        return userMapper.toUserResponse(user);
    }

    @Override
    @Transactional
    public UserResponse updateProfile(UpdateProfileRequest request) {
        User currentUser = currentUserService.getCurrentUser();

        if (request.getFullName() != null) {
            String name = request.getFullName().trim();
            currentUser.setFullName(name.isEmpty() ? null : name);
        }

        if (request.getPhone() != null) {
            String phone = request.getPhone().trim();
            currentUser.setPhone(phone.isEmpty() ? null : phone);
        }

        if (request.getDefaultUnit() != null) {
            String unit = request.getDefaultUnit().trim();
            currentUser.setDefaultUnit(unit.isEmpty() ? null : unit);
        }

        if (request.getAvatar() != null) {
            String avatar = request.getAvatar().trim();
            if (avatar.isEmpty()) {
                currentUser.setAvatar(null);
            } else {
                if (avatar.startsWith("data:image/")) {
                    if (!avatar.matches("^data:image\\/(png|jpeg|jpg|webp|gif);base64,[A-Za-z0-9+/=]+$")) {
                        throw new BadRequestException("Ảnh đại diện không hợp lệ. Chỉ chấp nhận định dạng PNG, JPG, WEBP, GIF.");
                    }
                    if (avatar.length() > 3_000_000) {
                        throw new BadRequestException("Kích thước ảnh đại diện quá lớn. Vui lòng chọn ảnh dưới 2MB.");
                    }
                    currentUser.setAvatar(avatar);
                } else if (avatar.startsWith("http://") || avatar.startsWith("https://")) {
                    if (avatar.length() > 1000) {
                        throw new BadRequestException("Đường dẫn ảnh đại diện quá dài");
                    }
                    currentUser.setAvatar(avatar);
                } else {
                    throw new BadRequestException("Định dạng ảnh đại diện không được hỗ trợ");
                }
            }
        }

        currentUser = userRepository.save(currentUser);

        if (auditLogService != null) {
            auditLogService.log(
                    currentUser.getUsername(),
                    currentUser.getRole() != null ? currentUser.getRole().name() : "ADMIN",
                    "USER_PROFILE_UPDATED",
                    "User",
                    currentUser.getId(),
                    "Cập nhật thông tin hồ sơ cá nhân"
            );
        }

        log.info("[PROFILE_UPDATED] User '{}' updated their profile", currentUser.getUsername());
        return userMapper.toUserResponse(currentUser);
    }

    private String getBaseKeycloakUrl() {
        if (adminUrl != null && !adminUrl.isBlank()) {
            return adminUrl.replaceAll("/+$", "");
        }
        int idx = tokenUri.indexOf("/realms/");
        if (idx > 0) {
            return tokenUri.substring(0, idx);
        }
        return "http://localhost:8180";
    }

    private String getAdminAccessToken() {
        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("grant_type", "password");
        formData.add("client_id", "admin-cli");
        formData.add("username", adminUsername);
        formData.add("password", adminPassword);

        String masterTokenUri = getBaseKeycloakUrl() + "/realms/master/protocol/openid-connect/token";
        try {
            ResponseEntity<Map> response = restClient.post()
                    .uri(masterTokenUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(formData)
                    .retrieve()
                    .toEntity(Map.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                return (String) response.getBody().get("access_token");
            }
            throw new UnauthorizedException("Unable to obtain Keycloak admin token");
        } catch (Exception e) {
            log.error("Failed to obtain Keycloak admin token at {}: {}", masterTokenUri, e.getMessage());
            throw new UnauthorizedException("Failed to obtain Keycloak admin token: " + e.getMessage());
        }
    }

    @Override
    @Transactional
    public MessageResponse changePassword(ChangePasswordRequest request) {
        String currentPassword = PasswordUtils.trimPassword(request.getCurrentPassword());
        String newPassword = PasswordUtils.trimPassword(request.getNewPassword());
        String confirmPassword = PasswordUtils.trimPassword(request.getConfirmPassword());

        if (currentPassword == null || currentPassword.isBlank()) {
            throw new BadRequestException("Current password cannot be blank");
        }
        if (newPassword == null || newPassword.isBlank()) {
            throw new BadRequestException("New password cannot be blank");
        }
        if (confirmPassword != null && !confirmPassword.isBlank()) {
            if (!confirmPassword.equals(newPassword)) {
                throw new BadRequestException("Confirm password does not match new password");
            }
        }

        User currentUser = currentUserService.getCurrentUser();
        String username = currentUser.getUsername();
        Role targetRole = currentUser.getRole() != null ? currentUser.getRole() : Role.ADMIN;
        passwordPolicyService.validatePassword(newPassword, targetRole, username, "newPassword");

        // 1. Verify current password by authenticating against Keycloak token endpoint
        MultiValueMap<String, String> verifyData = new LinkedMultiValueMap<>();
        verifyData.add("grant_type", "password");
        verifyData.add("client_id", clientId);
        verifyData.add("username", username);
        verifyData.add("password", currentPassword);

        try {
            ResponseEntity<Map> verifyResponse = restClient.post()
                    .uri(tokenUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(verifyData)
                    .retrieve()
                    .toEntity(Map.class);

            if (!verifyResponse.getStatusCode().is2xxSuccessful() || verifyResponse.getBody() == null) {
                throw new BadRequestException("Current password is incorrect");
            }
        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.BadRequest e) {
            log.warn("Change password rejected: incorrect current password for user '{}'", username);
            throw new BadRequestException("Current password is incorrect");
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error verifying current password for user '{}': {}", username, e.getMessage());
            throw new BadRequestException("Failed to verify current password: " + e.getMessage());
        }

        // 2. Obtain admin access token to call Keycloak Admin API
        String adminToken = getAdminAccessToken();
        String keycloakUserId = currentUser.getKeycloakUserId();

        // 3. If keycloakUserId is not cached, look it up by username
        if (keycloakUserId == null || keycloakUserId.isBlank()) {
            String searchUserUri = getBaseKeycloakUrl() + "/admin/realms/" + realm + "/users?username=" + username + "&exact=true";
            try {
                ResponseEntity<List> searchResponse = restClient.get()
                        .uri(searchUserUri)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .retrieve()
                        .toEntity(List.class);

                if (searchResponse.getStatusCode().is2xxSuccessful() && searchResponse.getBody() != null && !searchResponse.getBody().isEmpty()) {
                    Map<?, ?> firstUser = (Map<?, ?>) searchResponse.getBody().get(0);
                    keycloakUserId = (String) firstUser.get("id");
                    currentUser.setKeycloakUserId(keycloakUserId);
                    userRepository.save(currentUser);
                }
            } catch (Exception e) {
                log.error("Failed to query Keycloak user ID for '{}': {}", username, e.getMessage());
                throw new BadRequestException("Failed to query Keycloak user profile");
            }
        }

        if (keycloakUserId == null || keycloakUserId.isBlank()) {
            throw new BadRequestException("User not found in Keycloak realm");
        }

        // 4. Reset password via Keycloak Admin API
        String resetPasswordUri = getBaseKeycloakUrl() + "/admin/realms/" + realm + "/users/" + keycloakUserId + "/reset-password";
        Map<String, Object> passwordPayload = Map.of(
                "type", "password",
                "value", newPassword,
                "temporary", false
        );

        try {
            ResponseEntity<Void> resetResponse = restClient.put()
                    .uri(resetPasswordUri)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(passwordPayload)
                    .retrieve()
                    .toBodilessEntity();

            if (resetResponse.getStatusCode().is2xxSuccessful()) {
                log.info("[PASSWORD_CHANGED] Password changed successfully for user '{}'", username);
                return MessageResponse.of("Password changed successfully");
            }
            throw new BadRequestException("Failed to update password in Keycloak");
        } catch (Exception e) {
            log.error("Failed to reset password in Keycloak for user '{}': {}", username, e.getMessage());
            throw KeycloakErrorParser.parseException(e, "changePassword:" + username);
        }
    }
}
