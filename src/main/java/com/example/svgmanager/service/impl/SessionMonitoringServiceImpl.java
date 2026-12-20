package com.example.svgmanager.service.impl;

import com.example.svgmanager.dto.request.HeartbeatRequest;
import com.example.svgmanager.dto.response.*;
import com.example.svgmanager.entity.Dealer;
import com.example.svgmanager.entity.DeviceStatus;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.entity.UserDevice;
import com.example.svgmanager.entity.UserSessionEvent;
import com.example.svgmanager.exception.ErrorCodes;
import com.example.svgmanager.exception.ForbiddenException;
import com.example.svgmanager.exception.ResourceNotFoundException;
import com.example.svgmanager.exception.UnauthorizedException;
import com.example.svgmanager.repository.UserDeviceRepository;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.repository.UserSessionEventRepository;
import com.example.svgmanager.repository.UserSessionEventSpecification;
import com.example.svgmanager.security.CurrentUserService;
import com.example.svgmanager.service.KeycloakSessionService;
import com.example.svgmanager.service.KeycloakSessionService.SessionSnapshot;
import com.example.svgmanager.service.LoginSessionTrackingService;
import com.example.svgmanager.service.SessionMonitoringService;
import com.example.svgmanager.service.UserDeviceService;
import com.example.svgmanager.service.impl.SessionPresenceEvaluator.DeviceEvaluation;
import com.example.svgmanager.service.impl.SessionPresenceEvaluator.UserEvaluation;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class SessionMonitoringServiceImpl implements SessionMonitoringService {

    private static final DateTimeFormatter ISO_UTC = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    private final UserRepository userRepository;
    private final UserDeviceRepository userDeviceRepository;
    private final UserSessionEventRepository userSessionEventRepository;
    private final CurrentUserService currentUserService;
    private final KeycloakSessionService keycloakSessionService;
    private final SessionPresenceEvaluator sessionPresenceEvaluator;
    private final LoginSessionTrackingService loginSessionTrackingService;
    private final UserDeviceService userDeviceService;
    private final long onlineTimeoutSeconds;
    private final long heartbeatIntervalSeconds;

    public SessionMonitoringServiceImpl(
            UserRepository userRepository,
            UserDeviceRepository userDeviceRepository,
            UserSessionEventRepository userSessionEventRepository,
            CurrentUserService currentUserService,
            KeycloakSessionService keycloakSessionService,
            SessionPresenceEvaluator sessionPresenceEvaluator,
            LoginSessionTrackingService loginSessionTrackingService,
            UserDeviceService userDeviceService,
            @Value("${app.presence.online-timeout-seconds:90}") long onlineTimeoutSeconds,
            @Value("${app.presence.heartbeat-interval-seconds:30}") long heartbeatIntervalSeconds
    ) {
        this.userRepository = userRepository;
        this.userDeviceRepository = userDeviceRepository;
        this.userSessionEventRepository = userSessionEventRepository;
        this.currentUserService = currentUserService;
        this.keycloakSessionService = keycloakSessionService;
        this.sessionPresenceEvaluator = sessionPresenceEvaluator;
        this.loginSessionTrackingService = loginSessionTrackingService;
        this.userDeviceService = userDeviceService;
        this.onlineTimeoutSeconds = Math.max(15L, onlineTimeoutSeconds);
        this.heartbeatIntervalSeconds = Math.max(5L, heartbeatIntervalSeconds);
    }

    @Override
    @Transactional(readOnly = true)
    public SessionSummaryV2Response getSummary(Long dealerId) {
        ScopeContext scope = resolveScope(dealerId);
        SessionSnapshot snapshot = keycloakSessionService.getSnapshot();

        List<User> users = fetchScopedUsers(scope);
        List<UserDevice> devices = scope.dealerId() != null
                ? userDeviceRepository.findAllNonDeletedUsersDevicesByDealerId(scope.dealerId())
                : (scope.isAdmin() ? userDeviceRepository.findAllNonDeletedUsersDevices() : Collections.emptyList());

        if (!scope.isAdmin() && scope.dealerId() == null) {
            Set<Long> allowedUserIds = users.stream().map(User::getId).collect(Collectors.toSet());
            devices = userDeviceRepository.findAllNonDeletedUsersDevices().stream()
                    .filter(d -> d.getUser() != null && allowedUserIds.contains(d.getUser().getId()))
                    .toList();
        }

        Map<Long, List<UserDevice>> devicesByUserId = devices.stream()
                .filter(d -> d.getUser() != null)
                .collect(Collectors.groupingBy(d -> d.getUser().getId()));

        long onlineUsers = 0;
        long offlineUsers = 0;
        long authenticatedUsers = 0;
        long loggedOutUsers = 0;
        long expiredUsers = 0;
        long unknownUsers = 0;
        long neverLoggedInUsers = 0;
        long webSessionsCount = 0;
        long cuttingAppSessionsCount = 0;
        long totalActiveSessions = 0;

        for (User u : users) {
            if (u.getLastLoginAt() == null) {
                neverLoggedInUsers++;
            }
            UserEvaluation eval = sessionPresenceEvaluator.evaluateUser(u, devicesByUserId.getOrDefault(u.getId(), List.of()), snapshot);
            if ("ONLINE".equals(eval.presenceStatus())) {
                onlineUsers++;
            } else if ("OFFLINE".equals(eval.presenceStatus())) {
                offlineUsers++;
            }
            switch (eval.sessionStatus()) {
                case "AUTHENTICATED" -> authenticatedUsers++;
                case "LOGGED_OUT" -> loggedOutUsers++;
                case "EXPIRED" -> expiredUsers++;
                default -> unknownUsers++;
            }
            totalActiveSessions += eval.activeSessionCount();
            for (KeycloakSessionInfo s : eval.activeSessions()) {
                if ("CUTTING_APP".equalsIgnoreCase(s.clientType())) {
                    cuttingAppSessionsCount++;
                } else {
                    webSessionsCount++;
                }
            }
        }

        long activeDevices = 0;
        long revokedDevices = 0;
        long onlineDevices = 0;
        long offlineDevices = 0;

        for (UserDevice d : devices) {
            if (d.getStatus() == DeviceStatus.REVOKED) {
                revokedDevices++;
            } else {
                activeDevices++;
            }
            DeviceEvaluation dEval = sessionPresenceEvaluator.evaluateDevice(d, snapshot);
            if ("ONLINE".equals(dEval.presenceStatus())) {
                onlineDevices++;
            } else if ("OFFLINE".equals(dEval.presenceStatus())) {
                offlineDevices++;
            }
        }

        return new SessionSummaryV2Response(
                users.size(),
                onlineUsers,
                offlineUsers,
                authenticatedUsers,
                loggedOutUsers,
                expiredUsers,
                unknownUsers,
                neverLoggedInUsers,
                activeDevices,
                revokedDevices,
                onlineDevices,
                offlineDevices,
                totalActiveSessions,
                webSessionsCount,
                cuttingAppSessionsCount,
                snapshot.verified(),
                snapshot.checkedAt(),
                onlineTimeoutSeconds,
                heartbeatIntervalSeconds
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<LoginSessionEventResponse> getLoginHistory(
            String q,
            String username,
            Long userId,
            Long dealerId,
            String clientType,
            String eventType,
            String result,
            LocalDateTime from,
            LocalDateTime to,
            int page,
            int size
    ) {
        ScopeContext scope = resolveScope(dealerId);
        Set<Long> allowedUserIds = null;
        if (!scope.isAdmin()) {
            if (userId != null) {
                verifyUserInScope(userId, scope);
            }
            allowedUserIds = fetchScopedUserIdsIncludingSelf(scope);
            if (allowedUserIds.isEmpty() && scope.dealerId() == null) {
                return PageResponse.of(Page.empty());
            }
        }

        Pageable pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(200, Math.max(1, size)),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))
        );

        Specification<UserSessionEvent> spec = UserSessionEventSpecification.withFilters(
                q, username, userId, scope.dealerId(), allowedUserIds, clientType, eventType, result, from, to
        );
        Page<UserSessionEvent> eventPage = userSessionEventRepository.findAll(spec, pageable);
        return PageResponse.of(eventPage.map(LoginSessionEventResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportLoginHistoryCsv(
            String q,
            String username,
            Long userId,
            Long dealerId,
            String clientType,
            String eventType,
            String result,
            LocalDateTime from,
            LocalDateTime to
    ) {
        ScopeContext scope = resolveScope(dealerId);
        Set<Long> allowedUserIds = null;
        if (!scope.isAdmin()) {
            if (userId != null) {
                verifyUserInScope(userId, scope);
            }
            allowedUserIds = fetchScopedUserIdsIncludingSelf(scope);
        }

        List<UserSessionEvent> events;
        if (!scope.isAdmin() && (allowedUserIds == null || allowedUserIds.isEmpty()) && scope.dealerId() == null) {
            events = List.of();
        } else {
            Specification<UserSessionEvent> spec = UserSessionEventSpecification.withFilters(
                    q, username, userId, scope.dealerId(), allowedUserIds, clientType, eventType, result, from, to
            );
            Pageable limit = PageRequest.of(0, 5000, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
            events = userSessionEventRepository.findAll(spec, limit).getContent();
        }

        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append("ID,Time (UTC),Username,Role,Dealer,Client Type,Client Version,Device Name,Device ID,Session ID,Event Type,Result,Error Code,IP Address,Details\n");
        for (UserSessionEvent e : events) {
            sb.append(csvCell(e.getId()))
                    .append(',').append(csvCell(e.getCreatedAt() != null ? ISO_UTC.format(e.getCreatedAt()) : ""))
                    .append(',').append(csvCell(e.getUsername()))
                    .append(',').append(csvCell(e.getRole()))
                    .append(',').append(csvCell(e.getDealerName()))
                    .append(',').append(csvCell(e.getClientType()))
                    .append(',').append(csvCell(e.getClientVersion()))
                    .append(',').append(csvCell(e.getDeviceName()))
                    .append(',').append(csvCell(e.getDeviceId()))
                    .append(',').append(csvCell(e.getSessionId()))
                    .append(',').append(csvCell(e.getEventType()))
                    .append(',').append(csvCell(e.getResult()))
                    .append(',').append(csvCell(e.getErrorCode()))
                    .append(',').append(csvCell(e.getIpAddress()))
                    .append(',').append(csvCell(e.getDetails()))
                    .append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    @Transactional(readOnly = true)
    public UserSessionDetailV2Response getUserSessionDetail(Long userId) {
        ScopeContext scope = resolveScope(null);
        User user = verifyUserInScope(userId, scope);
        return buildSessionDetailForUser(user);
    }

    @Override
    @Transactional(readOnly = true)
    public UserSessionDetailV2Response getMySessionDetail() {
        User currentUser = currentUserService.getCurrentUser();
        return buildSessionDetailForUser(currentUser);
    }

    private UserSessionDetailV2Response buildSessionDetailForUser(User user) {
        List<UserDevice> devices = userDeviceRepository.findByUserIdOrderByStatusAscLastSeenAtDesc(user.getId());
        SessionSnapshot snapshot = keycloakSessionService.getSnapshot();
        UserEvaluation eval = sessionPresenceEvaluator.evaluateUser(user, devices, snapshot);

        List<SystemDeviceResponse> deviceResponses = devices.stream()
                .map(d -> {
                    DeviceEvaluation de = sessionPresenceEvaluator.evaluateDevice(d, snapshot);
                    return SystemDeviceResponse.from(
                            d,
                            de.sessionStatus(),
                            de.presenceStatus(),
                            de.sessionStartedAt(),
                            de.sessionLastAccessAt(),
                            de.checkedAt(),
                            de.sessionVerified()
                    );
                })
                .toList();

        return new UserSessionDetailV2Response(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getRole() != null ? user.getRole().name() : null,
                user.getDealer() != null ? user.getDealer().getId() : null,
                user.getDealer() != null ? user.getDealer().getName() : null,
                user.isEnabled(),
                user.getLastLoginAt(),
                user.getLastLogoutAt(),
                user.getLastSeenAt(),
                eval.sessionStatus(),
                eval.presenceStatus(),
                eval.sessionVerified(),
                eval.checkedAt(),
                eval.activeSessionCount(),
                eval.activeSessions(),
                deviceResponses
        );
    }

    @Override
    @Transactional
    public UserDeviceResponse revokeMyDevice(Long deviceRegistrationId) {
        User currentUser = currentUserService.getCurrentUser();
        String actorRole = currentUser.getRole() != null ? currentUser.getRole().name() : "USER";
        return userDeviceService.revoke(currentUser, deviceRegistrationId, currentUser.getUsername(), actorRole);
    }

    @Override
    @Transactional
    public HeartbeatResponse recordWebHeartbeat(HeartbeatRequest request, String clientIp) {
        User currentUser = currentUserService.getCurrentUser();
        String clientType = (request != null && StringUtils.hasText(request.clientType()))
                ? request.clientType().trim().toUpperCase()
                : "WEB";
        String ip = (request != null && StringUtils.hasText(request.ipAddress())) ? request.ipAddress() : clientIp;

        boolean throttled = loginSessionTrackingService.touchUserHeartbeat(currentUser, clientType, ip);
        return new HeartbeatResponse(
                "OK",
                LocalDateTime.now(ZoneOffset.UTC),
                "AUTHENTICATED",
                "ONLINE",
                heartbeatIntervalSeconds,
                onlineTimeoutSeconds,
                throttled
        );
    }

    @Override
    @Transactional
    public HeartbeatResponse recordInternalHeartbeat(HeartbeatRequest request, String clientIp) {
        User currentUser = currentUserService.getCurrentUser();
        String sessionId = currentUserService.getCurrentJwt()
                .map(jwt -> jwt.getClaimAsString("sid"))
                .orElse(null);

        UserDevice device = null;
        if (StringUtils.hasText(sessionId)) {
            device = userDeviceRepository.findByKeycloakSessionId(sessionId).orElse(null);
        }
        if (device == null && request != null && StringUtils.hasText(request.device())) {
            device = userDeviceRepository.findByUserIdAndDeviceId(currentUser.getId(), request.device().trim()).orElse(null);
        }

        if (userDeviceService.isEnforced()) {
            if (device == null || !device.isActive()
                    || (StringUtils.hasText(sessionId) && !sessionId.equals(device.getKeycloakSessionId()))) {
                throw new UnauthorizedException("Máy này đã bị gỡ khỏi tài khoản hoặc phiên không còn hiệu lực. Vui lòng đăng nhập lại.", ErrorCodes.SESSION_REVOKED);
            }
        }

        String ip = (request != null && StringUtils.hasText(request.ipAddress())) ? request.ipAddress() : clientIp;
        String version = request != null ? request.clientVersion() : null;
        boolean throttled = loginSessionTrackingService.touchDeviceHeartbeat(currentUser, device, version, ip);

        return new HeartbeatResponse(
                "OK",
                LocalDateTime.now(ZoneOffset.UTC),
                "AUTHENTICATED",
                "ONLINE",
                heartbeatIntervalSeconds,
                onlineTimeoutSeconds,
                throttled
        );
    }

    private ScopeContext resolveScope(Long requestedDealerId) {
        boolean isAdmin = currentUserService.isAdmin();
        boolean isAgent = currentUserService.isAgent();
        if (!isAdmin && !isAgent) {
            throw new ForbiddenException("Chỉ ADMIN hoặc AGENT mới có quyền xem giám sát phiên");
        }
        if (isAdmin) {
            return new ScopeContext(true, currentUserService.getCurrentUser(), requestedDealerId);
        }
        User agent = currentUserService.getCurrentUser();
        Long agentDealerId = (agent.getDealer() != null && !agent.getDealer().isDeleted())
                ? agent.getDealer().getId()
                : null;
        return new ScopeContext(false, agent, agentDealerId);
    }

    private List<User> fetchScopedUsers(ScopeContext scope) {
        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.or(cb.isNull(root.get("deleted")), cb.isFalse(root.get("deleted"))));
            Join<User, Dealer> dealerJoin = root.join("dealer", JoinType.LEFT);
            Join<User, User> agentJoin = root.join("agent", JoinType.LEFT);
            if (!scope.isAdmin()) {
                if (scope.dealerId() != null) {
                    predicates.add(cb.or(
                            cb.equal(dealerJoin.get("id"), scope.dealerId()),
                            cb.and(cb.isNull(dealerJoin.get("id")), cb.equal(agentJoin.get("id"), scope.currentUser().getId()))
                    ));
                } else {
                    predicates.add(cb.equal(agentJoin.get("id"), scope.currentUser().getId()));
                }
            } else if (scope.dealerId() != null) {
                predicates.add(cb.equal(dealerJoin.get("id"), scope.dealerId()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return userRepository.findAll(spec);
    }

    private Set<Long> fetchScopedUserIdsIncludingSelf(ScopeContext scope) {
        Set<Long> ids = fetchScopedUsers(scope).stream()
                .map(User::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (scope.currentUser() != null && scope.currentUser().getId() != null) {
            ids.add(scope.currentUser().getId());
        }
        return ids;
    }

    private User verifyUserInScope(Long userId, ScopeContext scope) {
        User user = userRepository.findById(userId)
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        if (!scope.isAdmin()) {
            boolean matchesSelf = scope.currentUser() != null && Objects.equals(userId, scope.currentUser().getId());
            boolean matchesDealer = scope.dealerId() != null && user.getDealer() != null
                    && Objects.equals(user.getDealer().getId(), scope.dealerId());
            boolean matchesAgent = user.getAgent() != null
                    && Objects.equals(user.getAgent().getId(), scope.currentUser().getId())
                    && (scope.dealerId() == null || user.getDealer() == null);
            if (!matchesSelf && !matchesDealer && !matchesAgent) {
                throw new ResourceNotFoundException("User not found with id: " + userId);
            }
        }
        return user;
    }

    private static String csvCell(Object value) {
        if (value == null) {
            return "";
        }
        String s = String.valueOf(value).replace("\"", "\"\"");
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            return "\"" + s + "\"";
        }
        return s;
    }

    private record ScopeContext(boolean isAdmin, User currentUser, Long dealerId) {
    }
}
