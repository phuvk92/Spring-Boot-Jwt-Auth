package com.example.svgmanager.service.impl;

import com.example.svgmanager.dto.response.DeviceStatsResponse;
import com.example.svgmanager.dto.response.PageResponse;
import com.example.svgmanager.dto.response.SystemDeviceResponse;
import com.example.svgmanager.entity.DeviceStatus;
import com.example.svgmanager.entity.Role;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.entity.UserDevice;
import com.example.svgmanager.exception.ForbiddenException;
import com.example.svgmanager.repository.UserDeviceRepository;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.security.CurrentUserService;
import com.example.svgmanager.service.DeviceManagementService;
import com.example.svgmanager.service.KeycloakSessionService;
import com.example.svgmanager.service.KeycloakSessionService.SessionSnapshot;
import com.example.svgmanager.service.impl.SessionPresenceEvaluator.DeviceEvaluation;
import com.example.svgmanager.service.impl.SessionPresenceEvaluator.UserEvaluation;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class DeviceManagementServiceImpl implements DeviceManagementService {

    private final UserDeviceRepository userDeviceRepository;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;
    private final int defaultMaxDevices;

    private KeycloakSessionService keycloakSessionService;
    private SessionPresenceEvaluator sessionPresenceEvaluator;

    @Autowired
    public DeviceManagementServiceImpl(
            UserDeviceRepository userDeviceRepository,
            UserRepository userRepository,
            CurrentUserService currentUserService,
            @Value("${app.device.max-per-user:1}") int defaultMaxDevices
    ) {
        this.userDeviceRepository = userDeviceRepository;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
        this.defaultMaxDevices = Math.max(1, defaultMaxDevices);
    }

    @Autowired(required = false)
    public void setKeycloakSessionService(KeycloakSessionService keycloakSessionService) {
        this.keycloakSessionService = keycloakSessionService;
    }

    @Autowired(required = false)
    public void setSessionPresenceEvaluator(SessionPresenceEvaluator sessionPresenceEvaluator) {
        this.sessionPresenceEvaluator = sessionPresenceEvaluator;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<SystemDeviceResponse> getDevices(
            String q,
            Long dealerId,
            Role userRole,
            String status,
            String presenceStatus,
            String sessionStatus,
            int page,
            int size,
            String sortBy,
            String sortDir
    ) {
        boolean isAdmin = currentUserService.isAdmin();
        boolean isAgent = currentUserService.isAgent();

        if (!isAdmin && !isAgent) {
            throw new ForbiddenException("Chỉ ADMIN hoặc AGENT mới có quyền xem danh sách thiết bị");
        }

        Long effectiveDealerId = dealerId;
        if (!isAdmin && isAgent) {
            User currentUser = currentUserService.getCurrentUser();
            effectiveDealerId = currentUser.getDealer() != null ? currentUser.getDealer().getId() : -1L;
        }

        String effectiveSortBy = "lastSeenAt";
        if (StringUtils.hasText(sortBy)) {
            String s = sortBy.trim();
            if ("firstSeenAt".equalsIgnoreCase(s)
                    || "lastSeenAt".equalsIgnoreCase(s)
                    || "deviceName".equalsIgnoreCase(s)
                    || "lastIp".equalsIgnoreCase(s)
                    || "status".equalsIgnoreCase(s)
                    || "revokedAt".equalsIgnoreCase(s)
                    || "id".equalsIgnoreCase(s)
                    || "deviceRegId".equalsIgnoreCase(s)) {
                effectiveSortBy = "deviceRegId".equalsIgnoreCase(s) ? "id" : s;
            }
        }

        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Sort sort = Sort.by(direction, effectiveSortBy).and(Sort.by(Sort.Direction.DESC, "id"));
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, size);

        String cleanQ = StringUtils.hasText(q) ? q.trim() : null;
        String cleanStatus = StringUtils.hasText(status) ? status.trim() : "ACTIVE";
        final Long scopedDealerId = effectiveDealerId;

        Specification<UserDevice> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            Join<UserDevice, User> userJoin = root.join("user", JoinType.INNER);
            predicates.add(cb.or(cb.isNull(userJoin.get("deleted")), cb.isFalse(userJoin.get("deleted"))));

            if (!"ALL".equalsIgnoreCase(cleanStatus)) {
                if ("REVOKED".equalsIgnoreCase(cleanStatus)) {
                    predicates.add(cb.equal(root.get("status"), DeviceStatus.REVOKED));
                } else {
                    predicates.add(cb.equal(root.get("status"), DeviceStatus.ACTIVE));
                }
            }

            if (scopedDealerId != null) {
                predicates.add(cb.equal(userJoin.get("dealer").get("id"), scopedDealerId));
            }

            if (userRole != null) {
                predicates.add(cb.equal(userJoin.get("role"), userRole));
            }

            if (cleanQ != null) {
                String pattern = "%" + cleanQ.toLowerCase() + "%";
                Predicate usernameMatch = cb.like(cb.lower(userJoin.get("username")), pattern);
                Predicate fullNameMatch = cb.like(cb.lower(userJoin.get("fullName")), pattern);
                Predicate deviceNameMatch = cb.like(cb.lower(root.get("deviceName")), pattern);
                Predicate ipMatch = cb.like(cb.lower(root.get("lastIp")), pattern);
                predicates.add(cb.or(usernameMatch, fullNameMatch, deviceNameMatch, ipMatch));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        SessionSnapshot snapshot = getSnapshotOrUnverified();
        boolean hasPresenceFilter = StringUtils.hasText(presenceStatus) && !"ALL".equalsIgnoreCase(presenceStatus.trim());
        boolean hasSessionFilter = StringUtils.hasText(sessionStatus) && !"ALL".equalsIgnoreCase(sessionStatus.trim());

        if (!hasPresenceFilter && !hasSessionFilter) {
            Pageable pageable = PageRequest.of(safePage, safeSize, sort);
            Page<UserDevice> pageResult = userDeviceRepository.findAll(spec, pageable);
            return PageResponse.of(pageResult.map(d -> toEnrichedResponse(d, snapshot)));
        }

        String targetPresence = hasPresenceFilter ? presenceStatus.trim().toUpperCase() : null;
        String targetSession = hasSessionFilter ? sessionStatus.trim().toUpperCase() : null;

        List<SystemDeviceResponse> filtered = userDeviceRepository.findAll(spec, sort).stream()
                .map(d -> toEnrichedResponse(d, snapshot))
                .filter(dto -> targetPresence == null || targetPresence.equalsIgnoreCase(dto.presenceStatus()))
                .filter(dto -> targetSession == null || targetSession.equalsIgnoreCase(dto.sessionStatus()))
                .toList();

        int fromIndex = Math.min(safePage * safeSize, filtered.size());
        int toIndex = Math.min(fromIndex + safeSize, filtered.size());
        List<SystemDeviceResponse> slice = filtered.subList(fromIndex, toIndex);
        Page<SystemDeviceResponse> resultPage = new PageImpl<>(slice, PageRequest.of(safePage, safeSize, sort), filtered.size());
        return PageResponse.of(resultPage);
    }

    @Override
    @Transactional(readOnly = true)
    public DeviceStatsResponse getStats() {
        boolean isAdmin = currentUserService.isAdmin();
        boolean isAgent = currentUserService.isAgent();

        if (!isAdmin && !isAgent) {
            throw new ForbiddenException("Chỉ ADMIN hoặc AGENT mới có quyền xem thống kê thiết bị");
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime activeNowSince = now.minusMinutes(15);
        LocalDateTime staleThreshold = now.minusDays(30);

        SessionSnapshot snapshot = getSnapshotOrUnverified();

        if (!isAdmin && isAgent) {
            User currentUser = currentUserService.getCurrentUser();
            Long dealerId = currentUser.getDealer() != null ? currentUser.getDealer().getId() : null;

            if (dealerId == null) {
                return new DeviceStatsResponse(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L);
            }

            long activeNow = userDeviceRepository.countActiveSinceAndDealerId(DeviceStatus.ACTIVE, activeNowSince, dealerId);
            long registered = userDeviceRepository.countByStatusAndDealerId(DeviceStatus.ACTIVE, dealerId);
            long usersAtLimit = userRepository.countUsersAtLimitAndDealerId(DeviceStatus.ACTIVE, defaultMaxDevices, dealerId);
            long staleDevices = userDeviceRepository.countStaleDevicesAndDealerId(DeviceStatus.ACTIVE, staleThreshold, dealerId);

            RealtimeStats realtime = computeRealtimeStats(dealerId, snapshot);
            return new DeviceStatsResponse(
                    activeNow, registered, usersAtLimit, staleDevices,
                    realtime.onlineNow(), realtime.activeSessions(), realtime.onlineUsers(), realtime.revokedDevices()
            );
        }

        long activeNow = userDeviceRepository.countActiveSince(DeviceStatus.ACTIVE, activeNowSince);
        long registered = userDeviceRepository.countByStatus(DeviceStatus.ACTIVE);
        long usersAtLimit = userRepository.countUsersAtLimit(DeviceStatus.ACTIVE, defaultMaxDevices);
        long staleDevices = userDeviceRepository.countStaleDevices(DeviceStatus.ACTIVE, staleThreshold);

        RealtimeStats realtime = computeRealtimeStats(null, snapshot);
        return new DeviceStatsResponse(
                activeNow, registered, usersAtLimit, staleDevices,
                realtime.onlineNow(), realtime.activeSessions(), realtime.onlineUsers(), realtime.revokedDevices()
        );
    }

    private SystemDeviceResponse toEnrichedResponse(UserDevice device, SessionSnapshot snapshot) {
        if (sessionPresenceEvaluator == null) {
            return SystemDeviceResponse.from(device);
        }
        DeviceEvaluation eval = sessionPresenceEvaluator.evaluateDevice(device, snapshot);
        return SystemDeviceResponse.from(
                device,
                eval.sessionStatus(),
                eval.presenceStatus(),
                eval.sessionStartedAt(),
                eval.sessionLastAccessAt(),
                eval.checkedAt(),
                eval.sessionVerified()
        );
    }

    private SessionSnapshot getSnapshotOrUnverified() {
        if (keycloakSessionService != null) {
            return keycloakSessionService.getSnapshot();
        }
        return SessionSnapshot.unverified(LocalDateTime.now(ZoneOffset.UTC));
    }

    private RealtimeStats computeRealtimeStats(Long dealerId, SessionSnapshot snapshot) {
        List<UserDevice> devices = dealerId != null
                ? userDeviceRepository.findAllNonDeletedUsersDevicesByDealerId(dealerId)
                : userDeviceRepository.findAllNonDeletedUsersDevices();

        long revokedDevices = 0;
        long onlineNow = 0;
        long deviceActiveSessions = 0;

        for (UserDevice d : devices) {
            if (d.getStatus() == DeviceStatus.REVOKED) {
                revokedDevices++;
            }
            if (sessionPresenceEvaluator != null) {
                DeviceEvaluation eval = sessionPresenceEvaluator.evaluateDevice(d, snapshot);
                if ("ONLINE".equals(eval.presenceStatus())) {
                    onlineNow++;
                }
                if ("AUTHENTICATED".equals(eval.sessionStatus())) {
                    deviceActiveSessions++;
                }
            }
        }

        long onlineUsers = 0;
        long totalUserSessions = 0;
        if (sessionPresenceEvaluator != null && snapshot.verified()) {
            Specification<User> userSpec = (root, query, cb) -> {
                List<Predicate> predicates = new ArrayList<>();
                predicates.add(cb.or(cb.isNull(root.get("deleted")), cb.isFalse(root.get("deleted"))));
                if (dealerId != null) {
                    predicates.add(cb.equal(root.get("dealer").get("id"), dealerId));
                }
                return cb.and(predicates.toArray(new Predicate[0]));
            };
            List<User> users = userRepository.findAll(userSpec);
            Map<Long, List<UserDevice>> byUser = devices.stream()
                    .filter(d -> d.getUser() != null)
                    .collect(Collectors.groupingBy(d -> d.getUser().getId()));
            for (User u : users) {
                UserEvaluation uEval = sessionPresenceEvaluator.evaluateUser(u, byUser.getOrDefault(u.getId(), List.of()), snapshot);
                if ("ONLINE".equals(uEval.presenceStatus())) {
                    onlineUsers++;
                }
                totalUserSessions += uEval.activeSessionCount();
            }
        }

        return new RealtimeStats(onlineNow, Math.max(totalUserSessions, deviceActiveSessions), onlineUsers, revokedDevices);
    }

    private record RealtimeStats(long onlineNow, long activeSessions, long onlineUsers, long revokedDevices) {
    }
}
