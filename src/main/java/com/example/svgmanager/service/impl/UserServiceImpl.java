package com.example.svgmanager.service.impl;

import com.example.svgmanager.util.PasswordUtils;
import com.example.svgmanager.util.UsernameUtils;

import com.example.svgmanager.dto.request.CreateUserRequest;
import com.example.svgmanager.dto.request.ResetPasswordRequest;
import com.example.svgmanager.dto.request.UpdateUserRequest;
import com.example.svgmanager.dto.request.UpdateUserRoleRequest;
import com.example.svgmanager.dto.request.UpdateUserStatusRequest;
import com.example.svgmanager.dto.response.AccountSupportResponse;
import com.example.svgmanager.dto.response.PageResponse;
import com.example.svgmanager.dto.response.UserDeviceResponse;
import com.example.svgmanager.dto.response.UserResponse;
import com.example.svgmanager.dto.response.UserStatsResponse;
import com.example.svgmanager.entity.PartLibraryCategory;
import com.example.svgmanager.entity.UserPartCategoryPermission;
import com.example.svgmanager.repository.PartLibraryCategoryRepository;
import com.example.svgmanager.repository.UserPartCategoryPermissionRepository;
import com.example.svgmanager.entity.Dealer;
import com.example.svgmanager.entity.DealerPackageHistory;
import com.example.svgmanager.entity.DeviceStatus;
import com.example.svgmanager.entity.Role;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.exception.BadRequestException;
import com.example.svgmanager.exception.ConflictException;
import com.example.svgmanager.exception.ErrorCodes;
import com.example.svgmanager.exception.ForbiddenException;
import com.example.svgmanager.exception.ResourceNotFoundException;
import com.example.svgmanager.mapper.UserMapper;
import com.example.svgmanager.repository.DealerPackageHistoryRepository;
import com.example.svgmanager.repository.DealerRepository;
import com.example.svgmanager.repository.SvgFileRepository;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.security.CurrentUserService;
import com.example.svgmanager.service.AuditLogService;
import com.example.svgmanager.service.KeycloakUserService;
import com.example.svgmanager.service.PasswordPolicyService;
import com.example.svgmanager.service.UserDeviceService;
import com.example.svgmanager.service.UserService;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.example.svgmanager.entity.UserDevice;
import com.example.svgmanager.repository.UserDeviceRepository;
import com.example.svgmanager.service.KeycloakSessionService;
import com.example.svgmanager.service.KeycloakSessionService.SessionSnapshot;
import com.example.svgmanager.service.impl.SessionPresenceEvaluator.UserEvaluation;
import org.springframework.data.domain.PageImpl;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class UserServiceImpl implements UserService {

    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Logger log = LoggerFactory.getLogger(UserServiceImpl.class);
    private Clock businessClock = Clock.system(BUSINESS_ZONE);

    void setBusinessClock(Clock businessClock) {
        this.businessClock = businessClock != null ? businessClock : Clock.system(BUSINESS_ZONE);
    }

    private LocalDate currentBusinessDate() {
        return LocalDate.now(businessClock);
    }

    private final UserRepository userRepository;
    private final DealerRepository dealerRepository;
    private final SvgFileRepository svgFileRepository;
    private final UserMapper userMapper;
    private final CurrentUserService currentUserService;
    private final KeycloakUserService keycloakUserService;
    private final UserDeviceService userDeviceService;
    private final AuditLogService auditLogService;
    private final DealerPackageHistoryRepository dealerPackageHistoryRepository;
    private final UserPartCategoryPermissionRepository userPartCategoryPermissionRepository;
    private final PartLibraryCategoryRepository partLibraryCategoryRepository;

    private KeycloakSessionService keycloakSessionService;
    private SessionPresenceEvaluator sessionPresenceEvaluator;
    private UserDeviceRepository userDeviceRepository;
    private PasswordPolicyService passwordPolicyService = new PasswordPolicyServiceImpl();

    @Autowired(required = false)
    public void setPasswordPolicyService(PasswordPolicyService passwordPolicyService) {
        if (passwordPolicyService != null) {
            this.passwordPolicyService = passwordPolicyService;
        }
    }

    @Autowired(required = false)
    public void setKeycloakSessionService(KeycloakSessionService keycloakSessionService) {
        this.keycloakSessionService = keycloakSessionService;
    }

    @Autowired(required = false)
    public void setSessionPresenceEvaluator(SessionPresenceEvaluator sessionPresenceEvaluator) {
        this.sessionPresenceEvaluator = sessionPresenceEvaluator;
    }

    @Autowired(required = false)
    public void setUserDeviceRepository(UserDeviceRepository userDeviceRepository) {
        this.userDeviceRepository = userDeviceRepository;
    }

    public UserServiceImpl(
            UserRepository userRepository,
            DealerRepository dealerRepository,
            SvgFileRepository svgFileRepository,
            UserMapper userMapper,
            CurrentUserService currentUserService,
            KeycloakUserService keycloakUserService,
            UserDeviceService userDeviceService
    ) {
        this(userRepository, dealerRepository, svgFileRepository, userMapper, currentUserService, keycloakUserService, userDeviceService, null, null);
    }

    public UserServiceImpl(
            UserRepository userRepository,
            DealerRepository dealerRepository,
            SvgFileRepository svgFileRepository,
            UserMapper userMapper,
            CurrentUserService currentUserService,
            KeycloakUserService keycloakUserService,
            UserDeviceService userDeviceService,
            AuditLogService auditLogService
    ) {
        this(userRepository, dealerRepository, svgFileRepository, userMapper, currentUserService, keycloakUserService, userDeviceService, auditLogService, null);
    }

    public UserServiceImpl(
            UserRepository userRepository,
            DealerRepository dealerRepository,
            SvgFileRepository svgFileRepository,
            UserMapper userMapper,
            CurrentUserService currentUserService,
            KeycloakUserService keycloakUserService,
            UserDeviceService userDeviceService,
            AuditLogService auditLogService,
            DealerPackageHistoryRepository dealerPackageHistoryRepository
    ) {
        this(userRepository, dealerRepository, svgFileRepository, userMapper, currentUserService, keycloakUserService, userDeviceService, auditLogService, dealerPackageHistoryRepository, null, null);
    }

    @Autowired
    public UserServiceImpl(
            UserRepository userRepository,
            DealerRepository dealerRepository,
            SvgFileRepository svgFileRepository,
            UserMapper userMapper,
            CurrentUserService currentUserService,
            KeycloakUserService keycloakUserService,
            UserDeviceService userDeviceService,
            @Autowired(required = false) AuditLogService auditLogService,
            @Autowired(required = false) DealerPackageHistoryRepository dealerPackageHistoryRepository,
            @Autowired(required = false) UserPartCategoryPermissionRepository userPartCategoryPermissionRepository,
            @Autowired(required = false) PartLibraryCategoryRepository partLibraryCategoryRepository
    ) {
        this.userRepository = userRepository;
        this.dealerRepository = dealerRepository;
        this.svgFileRepository = svgFileRepository;
        this.userMapper = userMapper;
        this.currentUserService = currentUserService;
        this.keycloakUserService = keycloakUserService;
        this.userDeviceService = userDeviceService;
        this.auditLogService = auditLogService;
        this.dealerPackageHistoryRepository = dealerPackageHistoryRepository;
        this.userPartCategoryPermissionRepository = userPartCategoryPermissionRepository;
        this.partLibraryCategoryRepository = partLibraryCategoryRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserStatsResponse getUserStats(
            String username,
            String email,
            Role role,
            Boolean enabled,
            String expirationStatus,
            Long dealerId,
            Boolean accountSupport
    ) {
        User currentUser = currentUserService.getCurrentUser();
        boolean isAdmin = currentUserService.isAdmin();
        boolean isAgent = currentUserService.isAgent();

        if (!isAdmin && accountSupport != null) {
            throw new ForbiddenException("Chỉ ADMIN được phép lọc danh sách tài khoản hỗ trợ", ErrorCodes.FORBIDDEN);
        }

        if (!isAdmin && isAgent && dealerId != null) {
            Long agentDealerId = resolveAgentDealerId(currentUser);
            if (!Objects.equals(dealerId, agentDealerId)) {
                throw new ForbiddenException("Đại lý không được phép xem thống kê người dùng của đại lý khác", ErrorCodes.FORBIDDEN);
            }
        }

        boolean hasFilters = org.springframework.util.StringUtils.hasText(username)
                || org.springframework.util.StringUtils.hasText(email)
                || enabled != null
                || org.springframework.util.StringUtils.hasText(expirationStatus)
                || dealerId != null
                || accountSupport != null;

        long adminCount;
        long agentCount;
        long userCount;

        if (!hasFilters) {
            if (isAdmin) {
                adminCount = (role == null || role == Role.ADMIN) ? userRepository.countByRoleAndDeletedFalse(Role.ADMIN) : 0;
                agentCount = (role == null || role == Role.AGENT) ? userRepository.countByRoleAndDeletedFalse(Role.AGENT) : 0;
                userCount = (role == null || role == Role.USER) ? userRepository.countByRoleAndDeletedFalse(Role.USER) : 0;
                return new UserStatsResponse(adminCount, agentCount, userCount);
            } else if (isAgent) {
                Long agentDealerId = resolveAgentDealerId(currentUser);
                if (agentDealerId != null) {
                    adminCount = 0;
                    agentCount = (role == null || role == Role.AGENT)
                            ? userRepository.countByRoleAndDeletedFalseAndAgentScope(Role.AGENT, currentUser.getId(), agentDealerId) : 0;
                    userCount = (role == null || role == Role.USER)
                            ? userRepository.countByRoleAndDeletedFalseAndAgentScope(Role.USER, currentUser.getId(), agentDealerId) : 0;
                    return new UserStatsResponse(adminCount, agentCount, userCount);
                } else {
                    adminCount = 0;
                    agentCount = (role == null || role == Role.AGENT)
                            ? userRepository.countByRoleAndDeletedFalseAndAgentId(Role.AGENT, currentUser.getId()) : 0;
                    userCount = (role == null || role == Role.USER)
                            ? userRepository.countByRoleAndDeletedFalseAndAgentId(Role.USER, currentUser.getId()) : 0;
                    return new UserStatsResponse(adminCount, agentCount, userCount);
                }
            }
        }

        Specification<User> baseSpec = buildUserSpecification(
                username,
                email,
                null,
                enabled,
                expirationStatus,
                dealerId,
                accountSupport,
                isAdmin,
                isAgent,
                currentUser
        );

        adminCount = (role == null || role == Role.ADMIN)
                ? userRepository.count(Specification.where(baseSpec).and((root, query, cb) -> cb.equal(root.get("role"), Role.ADMIN)))
                : 0;
        agentCount = (role == null || role == Role.AGENT)
                ? userRepository.count(Specification.where(baseSpec).and((root, query, cb) -> cb.equal(root.get("role"), Role.AGENT)))
                : 0;
        userCount = (role == null || role == Role.USER)
                ? userRepository.count(Specification.where(baseSpec).and((root, query, cb) -> cb.equal(root.get("role"), Role.USER)))
                : 0;

        return new UserStatsResponse(adminCount, agentCount, userCount);
    }

    private Specification<User> buildUserSpecification(
            String username,
            String email,
            Role role,
            Boolean enabled,
            String expirationStatus,
            Long dealerId,
            Boolean accountSupport,
            boolean isAdmin,
            boolean isAgent,
            User currentUser
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Filter out soft-deleted users
            predicates.add(cb.or(cb.isNull(root.get("deleted")), cb.isFalse(root.get("deleted"))));

            Join<User, Dealer> dealerJoin = null;
            Join<User, User> agentJoin = null;

            // Data scope isolation: AGENT only sees users strictly within own dealer (or own unlinked users if agent has no dealer)
            if (!isAdmin && isAgent) {
                dealerJoin = root.join("dealer", JoinType.LEFT);
                agentJoin = root.join("agent", JoinType.LEFT);
                Long agentDealerId = resolveAgentDealerId(currentUser);
                if (agentDealerId != null) {
                    predicates.add(cb.or(
                            cb.equal(dealerJoin.get("id"), agentDealerId),
                            cb.and(cb.isNull(dealerJoin.get("id")), cb.equal(agentJoin.get("id"), currentUser.getId()))
                    ));
                } else {
                    predicates.add(cb.and(
                            cb.isNull(dealerJoin.get("id")),
                            cb.equal(agentJoin.get("id"), currentUser.getId())
                    ));
                }
            }

            if (dealerId != null) {
                if (dealerJoin == null) {
                    dealerJoin = root.join("dealer", JoinType.LEFT);
                }
                if (agentJoin == null) {
                    agentJoin = root.join("agent", JoinType.LEFT);
                }
                Join<User, Dealer> agentDealerJoin = agentJoin.join("dealer", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.equal(dealerJoin.get("id"), dealerId),
                        cb.equal(agentDealerJoin.get("id"), dealerId)
                ));
            }

            if (org.springframework.util.StringUtils.hasText(username)) {
                String pattern = "%" + username.trim().toLowerCase() + "%";
                if (dealerJoin == null) {
                    dealerJoin = root.join("dealer", JoinType.LEFT);
                }
                if (agentJoin == null) {
                    agentJoin = root.join("agent", JoinType.LEFT);
                }
                Join<Dealer, User> dealerAgentJoin = dealerJoin.join("agentUser", JoinType.LEFT);

                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("username")), pattern),
                        cb.like(cb.lower(root.get("fullName")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern),
                        cb.like(cb.lower(agentJoin.get("username")), pattern),
                        cb.like(cb.lower(agentJoin.get("fullName")), pattern),
                        cb.like(cb.lower(dealerJoin.get("name")), pattern),
                        cb.like(cb.lower(dealerJoin.get("code")), pattern),
                        cb.like(cb.lower(dealerAgentJoin.get("username")), pattern),
                        cb.like(cb.lower(dealerAgentJoin.get("fullName")), pattern)
                ));
            }
            if (org.springframework.util.StringUtils.hasText(email)) {
                predicates.add(cb.like(cb.lower(root.get("email")), "%" + email.toLowerCase() + "%"));
            }
            if (role != null) {
                predicates.add(cb.equal(root.get("role"), role));
            }
            if (enabled != null) {
                predicates.add(cb.equal(root.get("enabled"), enabled));
            }
            if (accountSupport != null) {
                predicates.add(cb.equal(root.get("accountSupport"), accountSupport));
            }
            if (org.springframework.util.StringUtils.hasText(expirationStatus)) {
                LocalDate today = currentBusinessDate();
                switch (expirationStatus.toUpperCase()) {
                    case "EXPIRED" -> predicates.add(cb.and(
                            cb.notEqual(root.get("role"), Role.ADMIN),
                            cb.isNotNull(root.get("expirationDate")),
                            cb.lessThan(root.get("expirationDate"), today)
                    ));
                    case "VALID", "ACTIVE", "NOT_EXPIRED" -> predicates.add(cb.or(
                            cb.equal(root.get("role"), Role.ADMIN),
                            cb.isNull(root.get("expirationDate")),
                            cb.greaterThanOrEqualTo(root.get("expirationDate"), today)
                    ));
                    case "NO_EXPIRATION" -> predicates.add(cb.isNull(root.get("expirationDate")));
                    default -> {}
                }
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<UserResponse> getUsers(
            String username,
            String email,
            Role role,
            Boolean enabled,
            String expirationStatus,
            Long dealerId,
            String presenceStatus,
            String sessionStatus,
            Boolean accountSupport,
            int page,
            int size,
            String sortBy,
            String sortDirection
    ) {
        User currentUser = currentUserService.getCurrentUser();
        boolean isAdmin = currentUserService.isAdmin();
        boolean isAgent = currentUserService.isAgent();

        if (!isAdmin && accountSupport != null) {
            throw new ForbiddenException("Chỉ ADMIN được phép lọc danh sách tài khoản hỗ trợ", ErrorCodes.FORBIDDEN);
        }

        if (!isAdmin && isAgent && dealerId != null) {
            Long agentDealerId = resolveAgentDealerId(currentUser);
            if (!Objects.equals(dealerId, agentDealerId)) {
                throw new ForbiddenException("Đại lý không được phép xem danh sách người dùng của đại lý khác", ErrorCodes.FORBIDDEN);
            }
        }

        Sort.Direction direction = "ASC".equalsIgnoreCase(sortDirection) ? Sort.Direction.ASC : Sort.Direction.DESC;
        String validSortBy = org.springframework.util.StringUtils.hasText(sortBy) ? sortBy : "createdAt";
        Sort sort = Sort.by(direction, validSortBy);
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, size);

        Specification<User> spec = buildUserSpecification(
                username,
                email,
                role,
                enabled,
                expirationStatus,
                dealerId,
                accountSupport,
                isAdmin,
                isAgent,
                currentUser
        );

        SessionSnapshot snapshot = keycloakSessionService != null
                ? keycloakSessionService.getSnapshot()
                : SessionSnapshot.unverified(LocalDateTime.now(ZoneOffset.UTC));

        Map<Long, List<UserDevice>> devicesByUser = (userDeviceRepository != null && sessionPresenceEvaluator != null)
                ? userDeviceRepository.findAllNonDeletedUsersDevices().stream()
                        .filter(d -> d.getUser() != null)
                        .collect(Collectors.groupingBy(d -> d.getUser().getId()))
                : Collections.emptyMap();

        boolean hasPresenceFilter = org.springframework.util.StringUtils.hasText(presenceStatus)
                && !"ALL".equalsIgnoreCase(presenceStatus.trim());
        boolean hasSessionFilter = org.springframework.util.StringUtils.hasText(sessionStatus)
                && !"ALL".equalsIgnoreCase(sessionStatus.trim());

        if (!hasPresenceFilter && !hasSessionFilter) {
            Pageable pageable = PageRequest.of(safePage, safeSize, sort);
            Page<User> usersPage = userRepository.findAll(spec, pageable);
            return PageResponse.of(usersPage.map(u -> enrichUserResponse(u, devicesByUser.getOrDefault(u.getId(), List.of()), snapshot)));
        }

        String targetPresence = hasPresenceFilter ? presenceStatus.trim().toUpperCase() : null;
        String targetSession = hasSessionFilter ? sessionStatus.trim().toUpperCase() : null;

        List<UserResponse> filtered = userRepository.findAll(spec, sort).stream()
                .map(u -> enrichUserResponse(u, devicesByUser.getOrDefault(u.getId(), List.of()), snapshot))
                .filter(dto -> targetPresence == null || targetPresence.equalsIgnoreCase(dto.getPresenceStatus()))
                .filter(dto -> targetSession == null || targetSession.equalsIgnoreCase(dto.getSessionStatus()))
                .toList();

        int fromIndex = Math.min(safePage * safeSize, filtered.size());
        int toIndex = Math.min(fromIndex + safeSize, filtered.size());
        List<UserResponse> slice = filtered.subList(fromIndex, toIndex);
        Page<UserResponse> resultPage = new PageImpl<>(slice, PageRequest.of(safePage, safeSize, sort), filtered.size());
        return PageResponse.of(resultPage);
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        User user = findScopedUserById(id);
        SessionSnapshot snapshot = keycloakSessionService != null
                ? keycloakSessionService.getSnapshot()
                : SessionSnapshot.unverified(LocalDateTime.now(ZoneOffset.UTC));
        List<UserDevice> devices = userDeviceRepository != null
                ? userDeviceRepository.findByUserIdOrderByStatusAscLastSeenAtDesc(user.getId())
                : Collections.emptyList();
        return enrichUserResponse(user, devices, snapshot);
    }

    private UserResponse enrichUserResponse(User user, List<UserDevice> devices, SessionSnapshot snapshot) {
        UserResponse response = userMapper.toUserResponse(user);
        if (response != null) {
            if (devices != null) {
                int activeCount = (int) devices.stream()
                        .filter(d -> d != null && d.getStatus() == DeviceStatus.ACTIVE)
                        .count();
                response.setActiveDeviceCount(activeCount);
            }
            if (sessionPresenceEvaluator != null) {
                UserEvaluation eval = sessionPresenceEvaluator.evaluateUser(user, devices, snapshot);
                response.setSessionStatus(eval.sessionStatus());
                response.setPresenceStatus(eval.presenceStatus());
                response.setActiveSessionCount(eval.activeSessionCount());
                response.setSessionStartedAt(eval.sessionStartedAt());
                response.setSessionLastAccessAt(eval.sessionLastAccessAt());
                response.setClientTypes(eval.clientTypes());
                response.setSessionCheckedAt(eval.checkedAt());
                response.setSessionVerified(eval.sessionVerified());
            }
        }
        return response;
    }

    @Override
    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        User currentUser = currentUserService.getCurrentUser();
        boolean isAdmin = currentUserService.isAdmin();
        boolean isAgent = currentUserService.isAgent();

        if (!isAdmin && !isAgent) {
            throw new ForbiddenException("Access denied: only ADMIN or AGENT can create users");
        }

        if (!isAdmin && (request.getAccountSupport() != null || request.isAccountSupportExplicitlyNull())) {
            throw new ForbiddenException("Chỉ ADMIN mới có quyền thiết lập trạng thái tài khoản hỗ trợ", ErrorCodes.FORBIDDEN);
        }
        if (request.isAccountSupportExplicitlyNull()) {
            throw new BadRequestException(
                    "Giá trị accountSupport không được để trống (null)",
                    ErrorCodes.INVALID_ACCOUNT_SUPPORT,
                    "accountSupport"
            );
        }

        if (request.getEmail() == null || request.getEmail().isBlank()) {
            throw new BadRequestException("Địa chỉ email/gmail là bắt buộc");
        }

        String normalizedEmail = request.getEmail().trim().toLowerCase();

        // Username is mandatory and must follow strict standard rules
        String effectiveUsername = UsernameUtils.validateUsername(request.getUsername());

        if (userRepository.existsByUsername(effectiveUsername)) {
            throw new ConflictException("Tên đăng nhập đã tồn tại: " + effectiveUsername, ErrorCodes.USERNAME_ALREADY_EXISTS, "username");
        }

        String existingKcUser = keycloakUserService.findUserIdByUsername(effectiveUsername);
        if (existingKcUser != null) {
            throw new ConflictException("Tên đăng nhập đã tồn tại trên Keycloak: " + effectiveUsername, ErrorCodes.USERNAME_ALREADY_EXISTS, "username");
        }

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new ConflictException("Email/Gmail đã được sử dụng: " + normalizedEmail, ErrorCodes.EMAIL_ALREADY_EXISTS, "email");
        }

        Role assignedRole;
        User assignedAgent = null;
        Dealer targetDealer = null;
        Integer allocatedDays = request.getAllocatedDays();
        LocalDate effectiveExpirationDate = request.getExpirationDate();

        LocalDate today = currentBusinessDate();
        if (!(isAdmin && request.getRole() == Role.ADMIN)
                && effectiveExpirationDate != null
                && effectiveExpirationDate.isBefore(today)) {
            throw new BadRequestException("Không được chọn ngày trong quá khứ", "PAST_DATE_NOT_ALLOWED");
        }

        if (isAgent && !isAdmin) {
            // AGENT can only create USER under own agent scope
            if (request.getRole() != null && request.getRole() != Role.USER) {
                throw new ForbiddenException("Agent cannot create user with role: " + request.getRole());
            }
            if (request.getAgentId() != null && !request.getAgentId().equals(currentUser.getId())) {
                throw new ForbiddenException("Đại lý không được phép gán người dùng cho đại lý khác");
            }
            assignedRole = Role.USER;
            assignedAgent = currentUser;

            Long agentDealerId = resolveAgentDealerId(currentUser);
            if (agentDealerId != null) {
                if (request.getDealerId() != null && !request.getDealerId().equals(agentDealerId)) {
                    throw new ForbiddenException("Đại lý không được phép thêm người dùng thuộc đại lý khác");
                }

                // Pessimistic write lock dealer for quota validation and atomic deduction
                targetDealer = dealerRepository.findByIdForUpdate(agentDealerId)
                        .orElseThrow(() -> new BadRequestException("Đại lý không tồn tại"));

                // Package validations
                if (!"ACTIVE".equalsIgnoreCase(targetDealer.getPackageStatus())) {
                    throw new BadRequestException("Gói đại lý đang ở trạng thái không hoạt động (" + targetDealer.getPackageStatus() + ")");
                }
                if (targetDealer.isPackageExpired()) {
                    throw new BadRequestException("Gói đại lý đã hết hạn vào ngày " + targetDealer.getPackageExpiryDate() + ", không thể tạo tài khoản mới");
                }

                long currentAccounts = dealerRepository.countActiveUserAccountsByDealerId(targetDealer.getId());
                if (currentAccounts >= targetDealer.getMaxAccounts()) {
                    throw new BadRequestException("Đại lý đã đạt giới hạn tối đa " + targetDealer.getMaxAccounts() + " tài khoản Thợ cắt");
                }

                if (allocatedDays != null && allocatedDays <= 0) {
                    throw new BadRequestException("Số ngày phân bổ phải lớn hơn 0");
                }

                if (allocatedDays == null) {
                    if (request.getExpirationDate() != null) {
                        long diffDays = ChronoUnit.DAYS.between(today, request.getExpirationDate());
                        if (diffDays <= 0) {
                            throw new BadRequestException(
                                    "Ngày hết hạn trực tiếp phải sau ngày bắt đầu hiệu lực ít nhất 1 ngày (số ngày phân bổ phải lớn hơn 0)",
                                    "ALLOCATED_DAYS_MUST_BE_POSITIVE"
                            );
                        }
                        if (diffDays > Integer.MAX_VALUE) {
                            throw new BadRequestException("Số ngày phân bổ vượt quá giới hạn cho phép");
                        }
                        allocatedDays = (int) diffDays;
                    } else {
                        allocatedDays = 360; // Gói mặc định quy ước chuẩn 360 ngày / 1 năm
                    }
                }

                int remainingDays = targetDealer.getRemainingAllocatedDays();
                if (allocatedDays > remainingDays) {
                    throw new BadRequestException("Quỹ ngày còn lại của đại lý không đủ (còn lại: " + remainingDays + " ngày, yêu cầu: " + allocatedDays + " ngày)");
                }

                effectiveExpirationDate = today.plusDays(allocatedDays);
                if (targetDealer.getPackageExpiryDate() != null && effectiveExpirationDate.isAfter(targetDealer.getPackageExpiryDate())) {
                    throw new BadRequestException("Thời hạn tài khoản vượt quá ngày hết hạn của gói đại lý (" + targetDealer.getPackageExpiryDate() + ")");
                }
            } else {
                if (request.getDealerId() != null) {
                    throw new ForbiddenException("Tài khoản đại lý chưa được gán vào đại lý nào, không thể gán đại lý khác");
                }
                targetDealer = null;
            }
        } else {
            // ADMIN can create any role
            assignedRole = request.getRole() != null ? request.getRole() : Role.USER;

            if (assignedRole == Role.AGENT) {
                if (request.getDealerId() == null || request.getDealerId() <= 0) {
                    throw new BadRequestException(
                            "Vui lòng chọn Đại lý & Chi nhánh trực thuộc.",
                            "DEALER_REQUIRED",
                            "dealerId"
                    );
                }
                // Rule: Mỗi đại lý chỉ có duy nhất một tài khoản role AGENT
                targetDealer = dealerRepository.findByIdForUpdate(request.getDealerId())
                        .orElseThrow(() -> new BadRequestException("Đại lý không tồn tại với ID: " + request.getDealerId(), "DEALER_NOT_FOUND", "dealerId"));
                if (targetDealer.getAgentUser() != null || userRepository.existsByDealerIdAndRoleAndDeletedFalse(targetDealer.getId(), Role.AGENT)) {
                    throw new ConflictException("Đại lý '" + targetDealer.getName() + "' đã có tài khoản AGENT liên kết. Mỗi đại lý chỉ có duy nhất một tài khoản role AGENT.", "AGENT_ALREADY_EXISTS", "dealerId");
                }
                // Tài khoản AGENT không tính vào gói account và không tiêu thụ Quỹ ngày
                allocatedDays = 0;
                effectiveExpirationDate = null;
                assignedAgent = null;
            } else if (assignedRole == Role.USER) {
                if (request.getDealerId() == null || request.getDealerId() <= 0) {
                    throw new BadRequestException(
                            "Vui lòng chọn Đại lý & Chi nhánh trực thuộc.",
                            "DEALER_REQUIRED",
                            "dealerId"
                    );
                }
                targetDealer = dealerRepository.findByIdForUpdate(request.getDealerId())
                        .orElseThrow(() -> new BadRequestException("Đại lý không tồn tại với ID: " + request.getDealerId(), "DEALER_NOT_FOUND", "dealerId"));
                if (!"ACTIVE".equalsIgnoreCase(targetDealer.getPackageStatus())) {
                    throw new BadRequestException("Gói đại lý đang ở trạng thái không hoạt động (" + targetDealer.getPackageStatus() + ")");
                }
                if (targetDealer.isPackageExpired()) {
                    throw new BadRequestException("Gói đại lý đã hết hạn vào ngày " + targetDealer.getPackageExpiryDate() + ", không thể tạo tài khoản mới");
                }
                long currentAccounts = dealerRepository.countActiveUserAccountsByDealerId(targetDealer.getId());
                if (currentAccounts >= targetDealer.getMaxAccounts()) {
                    throw new BadRequestException("Đại lý đã đạt giới hạn tối đa " + targetDealer.getMaxAccounts() + " tài khoản Thợ cắt");
                }
                if (request.getExpirationDate() != null) {
                    // Single Source of Truth: when Admin specifies direct expirationDate,
                    // always compute allocatedDays on the server from today to expirationDate.
                    long diffDays = ChronoUnit.DAYS.between(today, request.getExpirationDate());
                    if (diffDays <= 0) {
                        throw new BadRequestException(
                                "Ngày hết hạn trực tiếp phải sau ngày bắt đầu hiệu lực ít nhất 1 ngày (số ngày phân bổ phải lớn hơn 0)",
                                "ALLOCATED_DAYS_MUST_BE_POSITIVE"
                        );
                    }
                    if (diffDays > Integer.MAX_VALUE) {
                        throw new BadRequestException("Số ngày phân bổ vượt quá giới hạn cho phép");
                    }
                    allocatedDays = (int) diffDays;
                    effectiveExpirationDate = request.getExpirationDate();
                } else {
                    if (allocatedDays != null && allocatedDays <= 0) {
                        throw new BadRequestException("Số ngày phân bổ cho Thợ cắt phải lớn hơn 0");
                    }
                    if (allocatedDays == null) {
                        allocatedDays = 360; // Gói mặc định quy ước chuẩn 360 ngày / 1 năm
                    }
                    effectiveExpirationDate = today.plusDays(allocatedDays);
                }
                int remainingDays = targetDealer.getRemainingAllocatedDays();
                if (allocatedDays > remainingDays) {
                    throw new BadRequestException("Quỹ ngày còn lại của đại lý không đủ (còn lại: " + remainingDays + " ngày, yêu cầu: " + allocatedDays + " ngày)");
                }
                if (targetDealer.getPackageExpiryDate() != null && effectiveExpirationDate.isAfter(targetDealer.getPackageExpiryDate())) {
                    throw new BadRequestException("Thời hạn tài khoản vượt quá ngày hết hạn của gói đại lý (" + targetDealer.getPackageExpiryDate() + ")");
                }
                assignedAgent = resolveDealerAgentUser(targetDealer);
            } else {
                // ADMIN role
                targetDealer = null;
                assignedAgent = null;
                allocatedDays = 0;
                effectiveExpirationDate = null;
            }
        }

        boolean enabled = request.getEnabled() != null ? request.getEnabled() : true;
        boolean accountSupport = isAdmin && Boolean.TRUE.equals(request.getAccountSupport());
        if (assignedRole == Role.ADMIN && accountSupport) {
            throw new BadRequestException(
                    "Tài khoản ADMIN không thể đánh dấu là tài khoản hỗ trợ",
                    ErrorCodes.ADMIN_ACCOUNT_SUPPORT_NOT_ALLOWED,
                    "accountSupport"
            );
        }
        if (assignedRole == Role.ADMIN) {
            accountSupport = false;
        }
        String trimmedInitialPassword = PasswordUtils.trimPassword(request.getPassword());
        passwordPolicyService.validatePassword(trimmedInitialPassword, assignedRole, effectiveUsername, "password");

        // Step 1: Create user in Keycloak (Identity Source of Truth)
        String keycloakUserId = keycloakUserService.createUser(
                effectiveUsername,
                normalizedEmail,
                trimmedInitialPassword,
                assignedRole,
                enabled,
                request.getFullName()
        );

        // Step 2: Create application user in PostgreSQL (Business Profile Source of Truth)
        // With rollback compensation if DB operation fails
        try {
            if (targetDealer != null && assignedRole == Role.USER && allocatedDays != null && allocatedDays > 0) {
                int currentUsed = targetDealer.getUsedAllocatedDays() != null ? targetDealer.getUsedAllocatedDays() : 0;
                targetDealer.setUsedAllocatedDays(currentUsed + allocatedDays);
                dealerRepository.save(targetDealer);
            }

            User user = User.builder()
                    .keycloakUserId(keycloakUserId)
                    .username(effectiveUsername)
                    .email(normalizedEmail)
                    .fullName(request.getFullName())
                    .phone(request.getPhone())
                    .role(assignedRole)
                    .agent(assignedAgent)
                    .dealer(targetDealer)
                    .enabled(enabled)
                    .deleted(false)
                    .allocatedDays(allocatedDays != null ? allocatedDays : 0)
                    .expirationDate(effectiveExpirationDate)
                    .accountSupport(accountSupport)
                    .build();

            User savedUser = userRepository.save(user);

            // If creating an AGENT, link agent_user_id on Dealer
            if (targetDealer != null && assignedRole == Role.AGENT) {
                targetDealer.setAgentUser(savedUser);
                dealerRepository.save(targetDealer);
            }

            if (request.getPartCategoryIds() != null && !request.getPartCategoryIds().isEmpty()
                    && userPartCategoryPermissionRepository != null && partLibraryCategoryRepository != null) {
                List<PartLibraryCategory> activeCategories = partLibraryCategoryRepository.findByIdInAndStatus(request.getPartCategoryIds(), "ACTIVE");
                if (activeCategories.size() != request.getPartCategoryIds().size()) {
                    throw new BadRequestException("Một hoặc nhiều danh mục không tồn tại hoặc không ở trạng thái ACTIVE");
                }
                for (PartLibraryCategory cat : activeCategories) {
                    UserPartCategoryPermission perm = new UserPartCategoryPermission(savedUser, cat, currentUser.getUsername());
                    userPartCategoryPermissionRepository.save(perm);
                }
            }

            if (targetDealer != null && assignedRole == Role.USER && allocatedDays != null && allocatedDays > 0 && dealerPackageHistoryRepository != null) {
                DealerPackageHistory history = DealerPackageHistory.builder()
                        .dealer(targetDealer)
                        .action("ALLOCATE_USER")
                        .previousMaxAccounts(targetDealer.getMaxAccounts())
                        .newMaxAccounts(targetDealer.getMaxAccounts())
                        .previousTotalDays(targetDealer.getTotalAllocatedDays())
                        .newTotalDays(targetDealer.getTotalAllocatedDays())
                        .usedDays(targetDealer.getUsedAllocatedDays())
                        .changeDays(allocatedDays)
                        .user(savedUser)
                        .notes("Phân bổ " + allocatedDays + " ngày cho tài khoản " + savedUser.getUsername())
                        .createdBy(currentUser.getUsername())
                        .build();
                dealerPackageHistoryRepository.save(history);
            }

            log.info("[USER_CREATED] Created user: username='{}', email='{}', id={}, keycloakId='{}', role={}, agentId={}, dealerId={}, allocatedDays={}, expirationDate={}",
                    savedUser.getUsername(), savedUser.getEmail(), savedUser.getId(), keycloakUserId, savedUser.getRole(),
                    assignedAgent != null ? assignedAgent.getId() : null,
                    targetDealer != null ? targetDealer.getId() : null,
                    savedUser.getAllocatedDays(), savedUser.getExpirationDate());

            if (savedUser.getExpirationDate() != null && auditLogService != null) {
                String actorUsername = currentUser.getUsername();
                String actorRole = currentUser.getRole() != null ? currentUser.getRole().name() : "ADMIN";
                String details = String.format("targetUserId=%d, operatorUserId=%d, oldExpirationDate=null, newExpirationDate=%s",
                        savedUser.getId(), currentUser.getId(), savedUser.getExpirationDate());
                auditLogService.log(actorUsername, actorRole, "USER_EXPIRATION_DATE_CREATED", "User", savedUser.getId(), details);
            }

            if (savedUser.isAccountSupport()) {
                logAccountSupportUpdated(currentUser, savedUser, false, true);
            }

            return userMapper.toUserResponse(savedUser);
        } catch (Exception ex) {
            log.error("[COMPENSATION_REQUIRED] Database save failed for user '{}' after Keycloak creation. Initiating rollback in Keycloak...",
                    effectiveUsername, ex);
            try {
                keycloakUserService.deleteUser(keycloakUserId);
                log.info("[COMPENSATION_SUCCESS] Cleaned up orphaned Keycloak user: '{}' (ID: {})",
                        effectiveUsername, keycloakUserId);
            } catch (Exception kcEx) {
                log.error("[COMPENSATION_FAILED] Failed to clean up Keycloak user '{}' (ID: {}). Manual cleanup may be required: {}",
                        effectiveUsername, keycloakUserId, kcEx.getMessage(), kcEx);
            }
            throw ex;
        }
    }

    @Override
    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        User user = findScopedUserById(id);
        User currentUser = currentUserService.getCurrentUser();
        boolean isAdmin = currentUserService.isAdmin();
        boolean isAgent = currentUserService.isAgent();

        if (isAgent && !isAdmin) {
            Long agentDealerId = resolveAgentDealerId(currentUser);
            if (request.getAgentId() != null && !Objects.equals(request.getAgentId(), currentUser.getId())) {
                throw new ForbiddenException("Đại lý không được phép gán người dùng cho đại lý khác");
            }
            if (request.getDealerId() != null && request.getDealerId() > 0 && !Objects.equals(request.getDealerId(), agentDealerId)) {
                throw new ForbiddenException("Đại lý không được phép chuyển người dùng sang đại lý khác");
            }
        }

        String oldEmail = user.getEmail();
        String normalizedEmail = request.getEmail().trim().toLowerCase();

        if (userRepository.existsByEmailAndIdNot(normalizedEmail, id)) {
            throw new ConflictException("Email/Gmail đã được sử dụng bởi người dùng khác: " + normalizedEmail, ErrorCodes.EMAIL_ALREADY_EXISTS, "email");
        }

        // Handle username update if provided and changed
        String requestedUsername = UsernameUtils.validateOptionalUsername(request.getUsername());
        if (requestedUsername != null && !requestedUsername.equals(user.getUsername())) {
            if (userRepository.existsByUsernameAndIdNot(requestedUsername, id)) {
                throw new ConflictException("Tên đăng nhập đã tồn tại: " + requestedUsername, ErrorCodes.USERNAME_ALREADY_EXISTS, "username");
            }
            String existingKcId = keycloakUserService.findUserIdByUsername(requestedUsername);
            if (existingKcId != null && !existingKcId.equals(user.getKeycloakUserId())) {
                throw new ConflictException("Tên đăng nhập đã tồn tại trên Keycloak: " + requestedUsername, ErrorCodes.USERNAME_ALREADY_EXISTS, "username");
            }
            if (StringUtils.hasText(user.getKeycloakUserId())) {
                keycloakUserService.updateUsername(user.getKeycloakUserId(), requestedUsername);
            }
            user.setUsername(requestedUsername);
        }

        user.setEmail(normalizedEmail);
        user.setFullName(request.getFullName());
        user.setPhone(request.getPhone());

        if (request.getEnabled() != null) {
            if (currentUser.getId().equals(id) && !request.getEnabled()) {
                throw new BadRequestException("Không thể tự vô hiệu hóa tài khoản của chính mình");
            }
            user.setEnabled(request.getEnabled());
        }

        LocalDate oldExpirationDate = user.getExpirationDate();
        LocalDate today = currentBusinessDate();
        Role oldRole = user.getRole();
        Role newRole = (isAdmin && request.getRole() != null) ? request.getRole() : oldRole;
        boolean upgradingToAdmin = oldRole != Role.ADMIN && newRole == Role.ADMIN;

        if (!isAdmin && (request.getAccountSupport() != null || request.isAccountSupportExplicitlyNull())) {
            throw new ForbiddenException("Chỉ ADMIN mới có quyền thay đổi trạng thái tài khoản hỗ trợ", ErrorCodes.FORBIDDEN);
        }
        if (request.isAccountSupportExplicitlyNull()) {
            throw new BadRequestException(
                    "Giá trị accountSupport không được để trống (null)",
                    ErrorCodes.INVALID_ACCOUNT_SUPPORT,
                    "accountSupport"
            );
        }
        boolean previousAccountSupport = user.isAccountSupport();
        boolean nextAccountSupport;
        if (newRole == Role.ADMIN) {
            if (Boolean.TRUE.equals(request.getAccountSupport())) {
                throw new BadRequestException(
                        "Tài khoản ADMIN không thể đánh dấu là tài khoản hỗ trợ",
                        ErrorCodes.ADMIN_ACCOUNT_SUPPORT_NOT_ALLOWED,
                        "accountSupport"
                );
            }
            nextAccountSupport = false;
        } else if (isAdmin && request.getAccountSupport() != null) {
            nextAccountSupport = request.getAccountSupport();
        } else {
            nextAccountSupport = previousAccountSupport;
        }
        user.setAccountSupport(nextAccountSupport);

        String rawPass = PasswordUtils.trimOptionalPassword(request.getPassword());
        if (StringUtils.hasText(rawPass) && !isAdmin && !currentUser.getId().equals(id)) {
            throw new ForbiddenException("Chỉ ADMIN mới có quyền đặt lại mật khẩu cho người dùng khác");
        }
        if (upgradingToAdmin && !StringUtils.hasText(rawPass)) {
            throw new BadRequestException(
                    "Khi nâng quyền tài khoản lên ADMIN, bắt buộc phải thiết lập mật khẩu mới đáp ứng chính sách bảo mật ADMIN",
                    ErrorCodes.PASSWORD_REQUIRED_ON_ADMIN_UPGRADE,
                    "password"
            );
        }
        if (StringUtils.hasText(rawPass)) {
            passwordPolicyService.validatePassword(rawPass, newRole, user.getUsername(), "password");
        }
        if (newRole != Role.ADMIN
                && request.getExpirationDate() != null
                && !Objects.equals(request.getExpirationDate(), oldExpirationDate)
                && request.getExpirationDate().isBefore(today)) {
            throw new BadRequestException("Không được chọn ngày trong quá khứ", "PAST_DATE_NOT_ALLOWED");
        }
        Dealer oldDealer = user.getDealer();
        Dealer targetDealer = oldDealer;

        if (newRole == Role.ADMIN) {
            targetDealer = null;
        } else if (isAdmin) {
            if (request.getDealerId() != null) {
                if (request.getDealerId() > 0) {
                    targetDealer = dealerRepository.findByIdForUpdate(request.getDealerId())
                            .orElseThrow(() -> new BadRequestException("Đại lý không tồn tại với ID: " + request.getDealerId()));
                } else {
                    targetDealer = null;
                }
            } else if (targetDealer != null && targetDealer.isDeleted()) {
                targetDealer = null;
            }
        }

        boolean dealerChanged = (oldDealer == null && targetDealer != null)
                || (oldDealer != null && targetDealer == null)
                || (oldDealer != null && targetDealer != null && !Objects.equals(oldDealer.getId(), targetDealer.getId()));

        if (newRole == Role.ADMIN) {
            if (dealerChanged && oldDealer != null && !oldDealer.isDeleted()) {
                int oldDays = user.getAllocatedDays() != null ? user.getAllocatedDays() : 0;
                if (oldDays > 0) {
                    dealerRepository.findByIdForUpdate(oldDealer.getId()).ifPresent(d -> {
                        d.setUsedAllocatedDays(Math.max(0, d.getUsedAllocatedDays() - oldDays));
                        dealerRepository.save(d);
                    });
                }
            }
            user.setDealer(null);
            user.setAgent(null);
            user.setAllocatedDays(0);
            user.setExpirationDate(null);
        } else if (newRole == Role.AGENT) {
            // Rule: Mỗi đại lý chỉ có duy nhất một tài khoản AGENT
            if (targetDealer != null) {
                if (userRepository.existsByDealerIdAndRoleAndIdNotAndDeletedFalse(targetDealer.getId(), Role.AGENT, user.getId())) {
                    throw new ConflictException("Đại lý '" + targetDealer.getName() + "' đã có tài khoản AGENT liên kết. Mỗi đại lý chỉ có duy nhất một tài khoản role AGENT.");
                }
            }
            if (dealerChanged && oldDealer != null && !oldDealer.isDeleted()) {
                int oldDays = user.getAllocatedDays() != null ? user.getAllocatedDays() : 0;
                if (oldDays > 0) {
                    dealerRepository.findByIdForUpdate(oldDealer.getId()).ifPresent(d -> {
                        d.setUsedAllocatedDays(Math.max(0, d.getUsedAllocatedDays() - oldDays));
                        dealerRepository.save(d);
                    });
                }
            }
            if (oldDealer != null && !Objects.equals(oldDealer.getId(), targetDealer != null ? targetDealer.getId() : null)) {
                if (oldDealer.getAgentUser() != null && Objects.equals(oldDealer.getAgentUser().getId(), user.getId())) {
                    oldDealer.setAgentUser(null);
                    dealerRepository.save(oldDealer);
                }
            }
            if (targetDealer != null) {
                targetDealer.setAgentUser(user);
                dealerRepository.save(targetDealer);
            }
            user.setDealer(targetDealer);
            user.setAgent(null);
            user.setAllocatedDays(0);
            user.setExpirationDate(null);
        } else {
            // Role.USER
            if (targetDealer == null) {
                if (dealerChanged && oldDealer != null && !oldDealer.isDeleted()) {
                    int oldDays = user.getAllocatedDays() != null ? user.getAllocatedDays() : 0;
                    if (oldDays > 0) {
                        dealerRepository.findByIdForUpdate(oldDealer.getId()).ifPresent(d -> {
                            d.setUsedAllocatedDays(Math.max(0, d.getUsedAllocatedDays() - oldDays));
                            dealerRepository.save(d);
                        });
                    }
                }
                user.setDealer(null);
                user.setAllocatedDays(0);
                if (isAgent && !isAdmin && request.getExpirationDate() != null && !Objects.equals(request.getExpirationDate(), oldExpirationDate)) {
                    throw new BadRequestException("Đại lý phải chọn thời hạn theo số ngày phân bổ từ quỹ gói");
                }
                user.setExpirationDate(request.getExpirationDate());
                if (request.getAgentId() != null) {
                    if (request.getAgentId() > 0) {
                        User agent = userRepository.findById(request.getAgentId())
                                .filter(u -> u.getRole() == Role.AGENT && !u.isDeleted())
                                .orElseThrow(() -> new BadRequestException("Assigned agent not found with id: " + request.getAgentId()));
                        user.setAgent(agent);
                    } else {
                        user.setAgent(null);
                    }
                }
            } else if (dealerChanged) {
                // Moving into a new dealer
                if (!"ACTIVE".equalsIgnoreCase(targetDealer.getPackageStatus())) {
                    throw new BadRequestException("Gói đại lý đang ở trạng thái không hoạt động (" + targetDealer.getPackageStatus() + ")");
                }
                if (targetDealer.isPackageExpired()) {
                    throw new BadRequestException("Gói đại lý đã hết hạn vào ngày " + targetDealer.getPackageExpiryDate() + ", không thể tạo/gán tài khoản");
                }
                long currentAccounts = dealerRepository.countActiveUserAccountsByDealerId(targetDealer.getId());
                if (currentAccounts >= targetDealer.getMaxAccounts()) {
                    throw new BadRequestException("Đại lý đã đạt giới hạn tối đa " + targetDealer.getMaxAccounts() + " tài khoản Thợ cắt");
                }

                int newDays = (request.getAllocatedDays() != null && request.getAllocatedDays() > 0)
                        ? request.getAllocatedDays()
                        : (user.getAllocatedDays() != null && user.getAllocatedDays() > 0 ? user.getAllocatedDays() : 360);

                int remainingDays = targetDealer.getRemainingAllocatedDays();
                if (newDays > remainingDays) {
                    throw new BadRequestException("Quỹ ngày còn lại của đại lý không đủ (còn lại: " + remainingDays + " ngày, yêu cầu: " + newDays + " ngày)");
                }

                LocalDate calculatedExp = today.plusDays(newDays);
                if (targetDealer.getPackageExpiryDate() != null && calculatedExp.isAfter(targetDealer.getPackageExpiryDate())) {
                    throw new BadRequestException("Thời hạn tài khoản vượt quá ngày hết hạn của gói đại lý (" + targetDealer.getPackageExpiryDate() + ")");
                }

                targetDealer.setUsedAllocatedDays(targetDealer.getUsedAllocatedDays() + newDays);
                dealerRepository.save(targetDealer);

                // Refund old dealer if valid and not deleted
                if (oldDealer != null && !oldDealer.isDeleted()) {
                    int oldDays = user.getAllocatedDays() != null ? user.getAllocatedDays() : 0;
                    if (oldDays > 0) {
                        dealerRepository.findByIdForUpdate(oldDealer.getId()).ifPresent(d -> {
                            d.setUsedAllocatedDays(Math.max(0, d.getUsedAllocatedDays() - oldDays));
                            dealerRepository.save(d);
                        });
                    }
                }

                user.setDealer(targetDealer);
                user.setAgent(resolveDealerAgentUser(targetDealer));
                user.setAllocatedDays(newDays);
                user.setExpirationDate(calculatedExp);

                if (dealerPackageHistoryRepository != null) {
                    DealerPackageHistory history = DealerPackageHistory.builder()
                            .dealer(targetDealer)
                            .action("ALLOCATE_USER")
                            .previousMaxAccounts(targetDealer.getMaxAccounts())
                            .newMaxAccounts(targetDealer.getMaxAccounts())
                            .previousTotalDays(targetDealer.getTotalAllocatedDays())
                            .newTotalDays(targetDealer.getTotalAllocatedDays())
                            .usedDays(targetDealer.getUsedAllocatedDays())
                            .changeDays(newDays)
                            .user(user)
                            .notes("Gán tài khoản " + user.getUsername() + " vào đại lý và phân bổ " + newDays + " ngày")
                            .createdBy(currentUser.getUsername())
                            .build();
                    dealerPackageHistoryRepository.save(history);
                }
            } else {
                // Same dealer
                user.setDealer(targetDealer);
                if (user.getAgent() == null) {
                    user.setAgent(resolveDealerAgentUser(targetDealer));
                }

                if (request.getAllocatedDays() != null) {
                    int oldDays = user.getAllocatedDays() != null ? user.getAllocatedDays() : 0;
                    int newDays;
                    if (isAdmin && request.getExpirationDate() != null && !Objects.equals(request.getExpirationDate(), oldExpirationDate)) {
                        if (oldExpirationDate != null && !oldExpirationDate.isBefore(today) && oldDays > 0) {
                            long deltaLong = ChronoUnit.DAYS.between(oldExpirationDate, request.getExpirationDate());
                            newDays = (int) Math.min(Integer.MAX_VALUE, oldDays + deltaLong);
                        } else {
                            long diffLong = ChronoUnit.DAYS.between(today, request.getExpirationDate());
                            newDays = (int) Math.min(Integer.MAX_VALUE, diffLong);
                        }
                    } else {
                        newDays = request.getAllocatedDays();
                    }
                    if (newDays <= 0) {
                        throw new BadRequestException("Số ngày phân bổ phải lớn hơn 0");
                    }
                    if (newDays != oldDays) {
                        Dealer lockedDealer = dealerRepository.findByIdForUpdate(targetDealer.getId())
                                .orElseThrow(() -> new BadRequestException("Đại lý không tồn tại"));
                        int delta = newDays - oldDays;
                        if (delta > 0) {
                            if (!"ACTIVE".equalsIgnoreCase(lockedDealer.getPackageStatus())) {
                                throw new BadRequestException("Gói đại lý đang ở trạng thái không hoạt động (" + lockedDealer.getPackageStatus() + ")");
                            }
                            if (lockedDealer.isPackageExpired()) {
                                throw new BadRequestException("Gói đại lý đã hết hạn, không thể gia hạn thêm ngày");
                            }
                            int remaining = lockedDealer.getRemainingAllocatedDays();
                            if (delta > remaining) {
                                throw new BadRequestException("Quỹ ngày còn lại của đại lý không đủ (còn lại: " + remaining + " ngày, cần thêm: " + delta + " ngày)");
                            }
                        }

                        LocalDate calculatedExp;
                        if (isAdmin && request.getExpirationDate() != null && !Objects.equals(request.getExpirationDate(), oldExpirationDate)) {
                            calculatedExp = request.getExpirationDate();
                        } else if (oldExpirationDate != null && !oldExpirationDate.isBefore(today)) {
                            calculatedExp = oldExpirationDate.plusDays(delta);
                        } else {
                            calculatedExp = today.plusDays(newDays);
                        }

                        if (lockedDealer.getPackageExpiryDate() != null && calculatedExp.isAfter(lockedDealer.getPackageExpiryDate())) {
                            throw new BadRequestException("Thời hạn tài khoản vượt quá ngày hết hạn của gói đại lý (" + lockedDealer.getPackageExpiryDate() + ")");
                        }

                        lockedDealer.setUsedAllocatedDays(lockedDealer.getUsedAllocatedDays() + delta);
                        dealerRepository.save(lockedDealer);

                        user.setAllocatedDays(newDays);
                        user.setExpirationDate(calculatedExp);

                        if (dealerPackageHistoryRepository != null) {
                            DealerPackageHistory history = DealerPackageHistory.builder()
                                    .dealer(lockedDealer)
                                    .action(delta > 0 ? "EXTEND_USER" : "REDUCE_USER")
                                    .previousMaxAccounts(lockedDealer.getMaxAccounts())
                                    .newMaxAccounts(lockedDealer.getMaxAccounts())
                                    .previousTotalDays(lockedDealer.getTotalAllocatedDays())
                                    .newTotalDays(lockedDealer.getTotalAllocatedDays())
                                    .usedDays(lockedDealer.getUsedAllocatedDays())
                                    .changeDays(delta)
                                    .user(user)
                                    .notes((delta > 0 ? "Gia hạn thêm " : "Giảm bớt ") + Math.abs(delta) + " ngày cho tài khoản " + user.getUsername())
                                    .createdBy(currentUser.getUsername())
                                    .build();
                            dealerPackageHistoryRepository.save(history);
                        }
                    }
                } else if (isAgent && !isAdmin && request.getExpirationDate() != null && !Objects.equals(request.getExpirationDate(), oldExpirationDate)) {
                    throw new BadRequestException("Đại lý phải chọn thời hạn theo số ngày phân bổ từ quỹ gói");
                } else if (isAdmin) {
                    user.setExpirationDate(request.getExpirationDate());
                }
            }
        }

        if (request.getRole() != null && request.getRole() != oldRole) {
            user.setRole(newRole);
            if (StringUtils.hasText(user.getKeycloakUserId())) {
                if (StringUtils.hasText(rawPass)) {
                    keycloakUserService.resetPassword(user.getKeycloakUserId(), rawPass);
                }
                keycloakUserService.updateRole(user.getKeycloakUserId(), oldRole, request.getRole());
            }
            if (upgradingToAdmin) {
                revokeAllUserSessionsOnAdminUpgrade(user, currentUser);
            }
        }

        if (!Objects.equals(oldExpirationDate, user.getExpirationDate()) && auditLogService != null) {
            String auditAction;
            if (oldExpirationDate == null && user.getExpirationDate() != null) {
                auditAction = "USER_EXPIRATION_DATE_CREATED";
            } else if (oldExpirationDate != null && user.getExpirationDate() == null) {
                auditAction = "USER_EXPIRATION_DATE_REMOVED";
            } else {
                auditAction = "USER_EXPIRATION_DATE_UPDATED";
            }
            String actorUsername = currentUser.getUsername();
            String actorRole = currentUser.getRole() != null ? currentUser.getRole().name() : "ADMIN";
            String details = String.format("targetUserId=%d, operatorUserId=%d, oldExpirationDate=%s, newExpirationDate=%s",
                    user.getId(), currentUser.getId(), oldExpirationDate, user.getExpirationDate());
            auditLogService.log(actorUsername, actorRole, auditAction, "User", user.getId(), details);
        }

        // F-57: số máy tối đa — chỉ ADMIN đổi được (Q3 chốt 28/09). 0 = về mặc định hệ thống.
        if (request.getMaxDevices() != null) {
            Integer wanted = request.getMaxDevices() > 0 ? request.getMaxDevices() : null;
            if (!Objects.equals(wanted, user.getMaxDevices())) {
                if (!currentUserService.isAdmin()) {
                    throw new ForbiddenException("Chỉ ADMIN được đổi số máy tối đa của tài khoản");
                }
                log.info("[USER_MAX_DEVICES] User id={} ({}) maxDevices {} -> {}",
                        user.getId(), user.getUsername(), user.getMaxDevices(), wanted);
                user.setMaxDevices(wanted);
            }
        }

        // Sync updates to Keycloak
        if (StringUtils.hasText(user.getKeycloakUserId())) {
            keycloakUserService.updateUser(user.getKeycloakUserId(), normalizedEmail, request.getEnabled(), user.getFullName());
            if (StringUtils.hasText(rawPass) && (request.getRole() == null || request.getRole() == oldRole)) {
                keycloakUserService.resetPassword(user.getKeycloakUserId(), rawPass);
            }
        }

        if (request.getPartCategoryIds() != null && userPartCategoryPermissionRepository != null && partLibraryCategoryRepository != null) {
            if (request.getPartCategoryIds().isEmpty()) {
                userPartCategoryPermissionRepository.deleteByUserId(user.getId());
            } else {
                List<PartLibraryCategory> activeCategories = partLibraryCategoryRepository.findByIdInAndStatus(request.getPartCategoryIds(), "ACTIVE");
                if (activeCategories.size() != request.getPartCategoryIds().size()) {
                    throw new BadRequestException("Một hoặc nhiều danh mục không tồn tại hoặc không ở trạng thái ACTIVE");
                }
                userPartCategoryPermissionRepository.deleteByUserIdAndPartLibraryCategoryIdNotIn(user.getId(), request.getPartCategoryIds());
                List<Long> currentIds = userPartCategoryPermissionRepository.findPartCategoryIdsByUserId(user.getId());
                for (PartLibraryCategory cat : activeCategories) {
                    if (!currentIds.contains(cat.getId())) {
                        UserPartCategoryPermission perm = new UserPartCategoryPermission(user, cat, currentUser.getUsername());
                        userPartCategoryPermissionRepository.save(perm);
                    }
                }
            }
        }

        User updatedUser = userRepository.save(user);
        if (previousAccountSupport != updatedUser.isAccountSupport()) {
            logAccountSupportUpdated(currentUser, updatedUser, previousAccountSupport, updatedUser.isAccountSupport());
        }
        log.info("[USER_UPDATED] User id={} ({}) updated successfully. Email changed: {} -> {}, allocatedDays={}, accountSupport={}",
                user.getId(), user.getUsername(), oldEmail, normalizedEmail, user.getAllocatedDays(), updatedUser.isAccountSupport());

        return userMapper.toUserResponse(updatedUser);
    }

    @Override
    @Transactional
    public void resetPassword(Long id, ResetPasswordRequest request) {
        User currentUser = currentUserService.getCurrentUser();
        boolean isAdmin = currentUserService.isAdmin();
        boolean isAgent = currentUserService.isAgent();
        if (!isAdmin && !isAgent) {
            throw new ForbiddenException("Bạn không có quyền đặt lại mật khẩu cho người dùng");
        }

        User user = findScopedUserById(id);
        if (!isAdmin) {
            if (user.getRole() != Role.USER || Objects.equals(user.getId(), currentUser.getId())) {
                throw new ForbiddenException("Đại lý chỉ được đặt lại mật khẩu cho tài khoản Thợ cắt thuộc đại lý của mình");
            }
        }

        String trimmedNewPassword = PasswordUtils.trimPassword(request.getNewPassword());
        passwordPolicyService.validatePassword(trimmedNewPassword, user.getRole(), user.getUsername(), "newPassword");

        String keycloakUserId = user.getKeycloakUserId();
        if (!StringUtils.hasText(keycloakUserId)) {
            // Fallback self-heal attempt by username lookup in Keycloak
            keycloakUserId = keycloakUserService.findUserIdByUsername(user.getUsername());
            if (StringUtils.hasText(keycloakUserId)) {
                user.setKeycloakUserId(keycloakUserId);
                userRepository.save(user);
            } else {
                throw new BadRequestException("Tài khoản chưa được liên kết với hệ thống xác thực Keycloak");
            }
        }

        keycloakUserService.resetPassword(keycloakUserId, trimmedNewPassword);

        if (auditLogService != null) {
            String actorUsername = currentUser.getUsername();
            String actorRole = currentUser.getRole() != null ? currentUser.getRole().name() : "ADMIN";
            String details = String.format("targetUserId=%d, targetUsername='%s', operatorUserId=%d",
                    user.getId(), user.getUsername(), currentUser.getId());
            auditLogService.log(actorUsername, actorRole, "ADMIN_RESET_PASSWORD", "User", user.getId(), details);
        }

        log.info("[ADMIN_PASSWORD_RESET] Admin id={} ({}) reset password for user id={} ({}) successfully",
                currentUser.getId(), currentUser.getUsername(), user.getId(), user.getUsername());
    }

    @Override
    @Transactional
    public UserResponse updateUserStatus(Long id, UpdateUserStatusRequest request) {
        User user = findScopedUserById(id);
        user.setEnabled(request.getEnabled());
        User updatedUser = userRepository.save(user);

        if (StringUtils.hasText(user.getKeycloakUserId())) {
            keycloakUserService.updateUser(user.getKeycloakUserId(), user.getEmail(), request.getEnabled());
        }

        if (!request.getEnabled()) {
            log.info("[USER_DISABLED] User id={} has been disabled", user.getId());
        } else {
            log.info("[USER_UPDATED] User id={} enabled status set to {}", user.getId(), request.getEnabled());
        }

        return userMapper.toUserResponse(updatedUser);
    }

    @Override
    @Transactional
    public UserResponse updateUserRole(Long id, UpdateUserRoleRequest request) {
        if (!currentUserService.isAdmin()) {
            throw new ForbiddenException("Only ADMIN can directly change user roles");
        }

        User currentUser = currentUserService.getCurrentUser();
        User user = findScopedUserById(id);
        Role oldRole = user.getRole();
        Role targetRole = request.getRole();
        boolean upgradingToAdmin = oldRole != Role.ADMIN && targetRole == Role.ADMIN;

        String rawUpgradePassword = PasswordUtils.trimOptionalPassword(request.getNewPassword());
        if (upgradingToAdmin) {
            if (!StringUtils.hasText(rawUpgradePassword)) {
                throw new BadRequestException(
                        "Khi nâng quyền tài khoản lên ADMIN, bắt buộc phải thiết lập mật khẩu mới đáp ứng chính sách bảo mật ADMIN",
                        ErrorCodes.PASSWORD_REQUIRED_ON_ADMIN_UPGRADE,
                        "newPassword"
                );
            }
            passwordPolicyService.validatePassword(rawUpgradePassword, Role.ADMIN, user.getUsername(), "newPassword");
        }

        if (targetRole == Role.AGENT && user.getDealer() != null) {
            if (userRepository.existsByDealerIdAndRoleAndIdNotAndDeletedFalse(user.getDealer().getId(), Role.AGENT, user.getId())) {
                throw new ConflictException("Đại lý '" + user.getDealer().getName() + "' đã có tài khoản AGENT liên kết. Mỗi đại lý chỉ có duy nhất một tài khoản role AGENT.");
            }
            user.setAllocatedDays(0);
            user.setExpirationDate(null);
            user.getDealer().setAgentUser(user);
            dealerRepository.save(user.getDealer());
        }

        if (StringUtils.hasText(user.getKeycloakUserId())) {
            if (upgradingToAdmin) {
                keycloakUserService.resetPassword(user.getKeycloakUserId(), rawUpgradePassword);
            }
            keycloakUserService.updateRole(user.getKeycloakUserId(), oldRole, targetRole);
        }

        boolean previousAccountSupport = user.isAccountSupport();
        if (targetRole == Role.ADMIN) {
            user.setAccountSupport(false);
        }

        user.setRole(targetRole);
        User updatedUser = userRepository.save(user);

        if (previousAccountSupport != updatedUser.isAccountSupport()) {
            logAccountSupportUpdated(currentUser, updatedUser, previousAccountSupport, updatedUser.isAccountSupport());
        }

        if (upgradingToAdmin) {
            revokeAllUserSessionsOnAdminUpgrade(updatedUser, currentUser);
        }

        log.info("[ROLE_CHANGED] User id={} ({}) role changed from {} to {}", user.getId(), user.getUsername(), oldRole, targetRole);
        return userMapper.toUserResponse(updatedUser);
    }

    @Override
    @Transactional
    public AccountSupportResponse updateAccountSupport(Long userId, Boolean accountSupport) {
        if (!currentUserService.isAdmin()) {
            throw new ForbiddenException("Chỉ ADMIN mới có quyền thay đổi trạng thái tài khoản hỗ trợ", ErrorCodes.FORBIDDEN);
        }
        if (accountSupport == null) {
            throw new BadRequestException(
                    "Giá trị accountSupport không được để trống (null)",
                    ErrorCodes.INVALID_ACCOUNT_SUPPORT,
                    "accountSupport"
            );
        }

        User currentUser = currentUserService.getCurrentUser();
        User targetUser = findScopedUserById(userId);
        if (targetUser.getRole() == Role.ADMIN && Boolean.TRUE.equals(accountSupport)) {
            throw new BadRequestException(
                    "Tài khoản ADMIN không thể đánh dấu là tài khoản hỗ trợ",
                    ErrorCodes.ADMIN_ACCOUNT_SUPPORT_NOT_ALLOWED,
                    "accountSupport"
            );
        }

        boolean previousValue = targetUser.isAccountSupport();
        boolean nextValue = targetUser.getRole() == Role.ADMIN ? false : Boolean.TRUE.equals(accountSupport);
        if (previousValue != nextValue) {
            targetUser.setAccountSupport(nextValue);
            User savedUser = userRepository.save(targetUser);
            logAccountSupportUpdated(currentUser, savedUser, previousValue, nextValue);
            log.info("[ACCOUNT_SUPPORT_UPDATED] User id={} ({}) accountSupport changed: {} -> {}",
                    savedUser.getId(), savedUser.getUsername(), previousValue, nextValue);
            return new AccountSupportResponse(savedUser.getId(), savedUser.isAccountSupport());
        }

        return new AccountSupportResponse(targetUser.getId(), targetUser.isAccountSupport());
    }

    private void logAccountSupportUpdated(User actor, User targetUser, boolean previousValue, boolean newValue) {
        if (auditLogService == null || actor == null || targetUser == null) {
            return;
        }
        String actorRole = actor.getRole() != null ? actor.getRole().name() : "ADMIN";
        Long targetDealerId = targetUser.getDealer() != null ? targetUser.getDealer().getId() : null;
        String details = String.format(
                "actorUserId=%d, actorUsername='%s', targetUserId=%d, targetUsername='%s', dealerId=%s, previousValue=%s, newValue=%s, result=SUCCESS",
                actor.getId(), actor.getUsername(), targetUser.getId(), targetUser.getUsername(), targetDealerId, previousValue, newValue);
        auditLogService.log(actor.getUsername(), actorRole, "ACCOUNT_SUPPORT_UPDATED", "User", targetUser.getId(), details);
    }

    private void revokeAllUserSessionsOnAdminUpgrade(User targetUser, User operator) {
        if (userDeviceService != null) {
            userDeviceService.revokeOtherSessions(targetUser, null);
        }
        if (StringUtils.hasText(targetUser.getKeycloakUserId())) {
            keycloakUserService.logoutUserSessions(targetUser.getKeycloakUserId());
        }
        if (auditLogService != null && operator != null) {
            String actorRole = operator.getRole() != null ? operator.getRole().name() : "ADMIN";
            String details = String.format("targetUserId=%d, targetUsername='%s', action=ROLE_UPGRADED_TO_ADMIN_SESSIONS_REVOKED",
                    targetUser.getId(), targetUser.getUsername());
            auditLogService.log(operator.getUsername(), actorRole, "USER_ROLE_UPGRADED_TO_ADMIN", "User", targetUser.getId(), details);
        }
    }

    @Override
    @Transactional
    public void deleteUser(Long id) {
        User currentUser = currentUserService.getCurrentUser();
        if (currentUser.getId().equals(id)) {
            throw new BadRequestException("Cannot delete your own account");
        }

        User user = findScopedUserById(id);

        if (user.getRole() == Role.AGENT && user.getDealer() != null) {
            Dealer d = user.getDealer();
            if (d.getAgentUser() != null && Objects.equals(d.getAgentUser().getId(), user.getId())) {
                d.setAgentUser(null);
                dealerRepository.save(d);
            }
        }

        if (user.getDealer() != null && dealerPackageHistoryRepository != null) {
            DealerPackageHistory history = DealerPackageHistory.builder()
                    .dealer(user.getDealer())
                    .action("DELETE_USER")
                    .previousMaxAccounts(user.getDealer().getMaxAccounts())
                    .newMaxAccounts(user.getDealer().getMaxAccounts())
                    .previousTotalDays(user.getDealer().getTotalAllocatedDays())
                    .newTotalDays(user.getDealer().getTotalAllocatedDays())
                    .usedDays(user.getDealer().getUsedAllocatedDays())
                    .changeDays(0)
                    .user(user)
                    .notes("Xóa tài khoản " + user.getUsername() + ", không hoàn lại " + (user.getAllocatedDays() != null ? user.getAllocatedDays() : 0) + " ngày đã phân bổ theo chính sách hiện tại")
                    .createdBy(currentUser.getUsername())
                    .build();
            dealerPackageHistoryRepository.save(history);
        }

        boolean hasSvg = svgFileRepository.existsByUploadedBy(user);
        boolean hasChildUsers = userRepository.existsByAgent(user);

        // Soft-delete if user has business references (SVGs, child users) to preserve audit/history
        if (hasSvg || hasChildUsers) {
            long ts = System.currentTimeMillis();
            String originalUsername = user.getUsername();
            user.setUsername(appendDeletedSuffix(user.getUsername(), ts, 255));
            user.setEmail(appendDeletedSuffix(user.getEmail(), ts, 255));
            user.setDeleted(true);
            user.setEnabled(false);
            userRepository.save(user);

            if (StringUtils.hasText(user.getKeycloakUserId())) {
                try {
                    keycloakUserService.deleteUser(user.getKeycloakUserId());
                } catch (Exception e) {
                    log.error("Failed to delete Keycloak user {} on soft delete", user.getKeycloakUserId(), e);
                }
            }
            log.info("[USER_SOFT_DELETED] User soft-deleted to maintain business history: id={}, originalUsername='{}', hasSvg={}, hasChildUsers={}", user.getId(), originalUsername, hasSvg, hasChildUsers);
            return;
        }

        // Hard-delete if no business references exist
        if (userPartCategoryPermissionRepository != null) {
            userPartCategoryPermissionRepository.deleteByUserId(user.getId());
        }
        userRepository.delete(user);
        if (StringUtils.hasText(user.getKeycloakUserId())) {
            keycloakUserService.deleteUser(user.getKeycloakUserId());
        }
        log.info("[USER_DELETED] User hard-deleted successfully: id={}, username='{}'", id, user.getUsername());
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserDeviceResponse> getUserDevices(Long id) {
        User user = findScopedUserById(id);
        return userDeviceService.listDevices(user, null);
    }

    @Override
    @Transactional
    public UserDeviceResponse revokeUserDevice(Long id, Long deviceRegistrationId) {
        User user = findScopedUserById(id);
        User actor = currentUserService.getCurrentUser();
        return userDeviceService.revoke(user, deviceRegistrationId, actor.getUsername(), actor.getRole().name());
    }

    private User findScopedUserById(Long id) {
        User user;
        if (currentUserService.isAdmin()) {
            user = userRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        } else if (currentUserService.isAgent()) {
            User currentUser = currentUserService.getCurrentUser();
            Long currentAgentId = currentUser.getId();
            Long agentDealerId = resolveAgentDealerId(currentUser);

            user = userRepository.findById(id)
                    .filter(u -> {
                        if (u.getId().equals(currentAgentId)) {
                            return true;
                        }
                        if (agentDealerId != null) {
                            if (u.getDealer() != null) {
                                return u.getDealer().getId().equals(agentDealerId);
                            }
                            return u.getAgent() != null && u.getAgent().getId().equals(currentAgentId);
                        }
                        return u.getDealer() == null
                                && u.getAgent() != null
                                && u.getAgent().getId().equals(currentAgentId);
                    })
                    .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        } else {
            throw new ForbiddenException("Access denied: insufficient privileges");
        }

        if (user.isDeleted()) {
            throw new ResourceNotFoundException("User not found with id: " + id);
        }

        return user;
    }

    private Long resolveAgentDealerId(User agentUser) {
        if (agentUser == null) {
            return null;
        }
        if (agentUser.getDealer() != null && !agentUser.getDealer().isDeleted()) {
            return agentUser.getDealer().getId();
        }
        if (agentUser.getId() != null) {
            return dealerRepository.findByAgentUserIdAndDeletedFalse(agentUser.getId())
                    .map(Dealer::getId)
                    .orElse(null);
        }
        return null;
    }

    private User resolveDealerAgentUser(Dealer dealer) {
        if (dealer == null) {
            return null;
        }
        if (dealer.getAgentUser() != null) {
            return dealer.getAgentUser();
        }
        return userRepository.findByDealerIdAndRoleAndDeletedFalse(dealer.getId(), Role.AGENT).orElse(null);
    }

    private static String appendDeletedSuffix(String value, long ts, int maxLength) {
        if (value == null) return null;
        String suffix = "_deleted_" + ts;
        if (value.length() + suffix.length() > maxLength) {
            return value.substring(0, maxLength - suffix.length()) + suffix;
        }
        return value + suffix;
    }
}
