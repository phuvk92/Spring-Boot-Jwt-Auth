package com.example.svgmanager.service;

import com.example.svgmanager.dto.internal.InternalLoginResponse;
import com.example.svgmanager.dto.internal.InternalUserResponse;
import com.example.svgmanager.dto.request.CreateUserRequest;
import com.example.svgmanager.dto.request.UpdateUserRequest;
import com.example.svgmanager.dto.request.UpdateUserRoleRequest;
import com.example.svgmanager.dto.response.AccountSupportResponse;
import com.example.svgmanager.dto.response.UserResponse;
import com.example.svgmanager.dto.response.UserSummaryResponse;
import com.example.svgmanager.entity.Dealer;
import com.example.svgmanager.entity.Role;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.exception.BadRequestException;
import com.example.svgmanager.exception.ErrorCodes;
import com.example.svgmanager.exception.ForbiddenException;
import com.example.svgmanager.mapper.UserMapper;
import com.example.svgmanager.repository.DealerPackageHistoryRepository;
import com.example.svgmanager.repository.DealerRepository;
import com.example.svgmanager.repository.SvgFileRepository;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.security.CurrentUserService;
import com.example.svgmanager.service.impl.UserServiceImpl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Account Support Flag Unit Tests")
class AccountSupportUnitTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private DealerRepository dealerRepository;
    @Mock
    private SvgFileRepository svgFileRepository;
    @Mock
    private CurrentUserService currentUserService;
    @Mock
    private KeycloakUserService keycloakUserService;
    @Mock
    private UserDeviceService userDeviceService;
    @Mock
    private AuditLogService auditLogService;
    @Mock
    private DealerPackageHistoryRepository dealerPackageHistoryRepository;

    private UserMapper userMapper;
    private UserServiceImpl userService;
    private ObjectMapper objectMapper;

    private User adminActor;
    private User agentActor;
    private User regularActor;
    private Dealer dealer;

    @BeforeEach
    void setUp() {
        userMapper = new UserMapper();
        userService = new UserServiceImpl(
                userRepository,
                dealerRepository,
                svgFileRepository,
                userMapper,
                currentUserService,
                keycloakUserService,
                userDeviceService,
                auditLogService,
                dealerPackageHistoryRepository
        );
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

        dealer = Dealer.builder()
                .id(10L)
                .code("DL-10")
                .name("Dealer Ten")
                .status("ACTIVE")
                .packageStatus("ACTIVE")
                .packageExpiryDate(LocalDate.now().plusYears(1))
                .maxAccounts(10)
                .totalAllocatedDays(3600)
                .usedAllocatedDays(0)
                .deleted(false)
                .build();

        adminActor = User.builder().id(1L).username("sys_admin").role(Role.ADMIN).enabled(true).build();
        agentActor = User.builder().id(2L).username("agent_ten").role(Role.AGENT).dealer(dealer).enabled(true).build();
        regularActor = User.builder().id(3L).username("user_ten").role(Role.USER).dealer(dealer).enabled(true).build();

        when(keycloakUserService.createUser(anyString(), anyString(), anyString(), any(Role.class), anyBoolean(), any()))
                .thenReturn("kc-uuid-new");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) u.setId(99L);
            return u;
        });
        when(dealerRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(dealer));
        when(dealerRepository.countActiveUserAccountsByDealerId(10L)).thenReturn(0L);
    }

    private void mockCaller(User caller) {
        when(currentUserService.getCurrentUser()).thenReturn(caller);
        when(currentUserService.isAdmin()).thenReturn(caller.getRole() == Role.ADMIN);
        when(currentUserService.isAgent()).thenReturn(caller.getRole() == Role.AGENT);
    }

    @Test
    @DisplayName("Create USER without accountSupport defaults to false")
    void createUser_WithoutAccountSupport_DefaultsFalse() {
        mockCaller(adminActor);
        CreateUserRequest req = CreateUserRequest.builder()
                .username("worker_default")
                .email("worker_default@pcut.vn")
                .password("pcut2026")
                .role(Role.USER)
                .dealerId(10L)
                .build();

        UserResponse res = userService.createUser(req);
        assertThat(res.isAccountSupport()).isFalse();
    }

    @Test
    @DisplayName("ADMIN creates USER and AGENT with accountSupport = true -> succeeds")
    void adminCreateUserAndAgent_WithAccountSupportTrue_Succeeds() {
        mockCaller(adminActor);
        CreateUserRequest userReq = CreateUserRequest.builder()
                .username("support_worker")
                .email("support_worker@pcut.vn")
                .password("pcut2026")
                .role(Role.USER)
                .dealerId(10L)
                .accountSupport(true)
                .build();
        UserResponse userRes = userService.createUser(userReq);
        assertThat(userRes.isAccountSupport()).isTrue();
        verify(auditLogService).log(eq("sys_admin"), eq("ADMIN"), eq("ACCOUNT_SUPPORT_UPDATED"), eq("User"), eq(99L), contains("newValue=true"));

        CreateUserRequest agentReq = CreateUserRequest.builder()
                .username("support_agent")
                .email("support_agent@pcut.vn")
                .password("pcut2026")
                .role(Role.AGENT)
                .dealerId(10L)
                .accountSupport(true)
                .build();
        UserResponse agentRes = userService.createUser(agentReq);
        assertThat(agentRes.isAccountSupport()).isTrue();
    }

    @Test
    @DisplayName("ADMIN creates ADMIN with accountSupport = true -> rejected")
    void adminCreateAdmin_WithAccountSupportTrue_Rejected() {
        mockCaller(adminActor);
        CreateUserRequest req = CreateUserRequest.builder()
                .username("bad_support_admin")
                .email("bad_admin@pcut.vn")
                .password("AdminPass123!")
                .role(Role.ADMIN)
                .accountSupport(true)
                .build();

        assertThatThrownBy(() -> userService.createUser(req))
                .isInstanceOf(BadRequestException.class)
                .extracting(e -> ((BadRequestException) e).getCode())
                .isEqualTo(ErrorCodes.ADMIN_ACCOUNT_SUPPORT_NOT_ALLOWED);
    }

    @Test
    @DisplayName("ADMIN updates accountSupport false->true->false and omitting preserves current value")
    void adminUpdate_ToggleAndPreserveAccountSupport() {
        mockCaller(adminActor);
        User target = User.builder()
                .id(50L).username("worker50").email("w50@pcut.vn").role(Role.USER)
                .dealer(dealer).enabled(true).accountSupport(false).build();
        when(userRepository.findById(50L)).thenReturn(Optional.of(target));

        // false -> true
        UpdateUserRequest enableReq = UpdateUserRequest.builder()
                .email("w50@pcut.vn").role(Role.USER).dealerId(10L).enabled(true).accountSupport(true).build();
        UserResponse afterEnable = userService.updateUser(50L, enableReq);
        assertThat(afterEnable.isAccountSupport()).isTrue();
        verify(auditLogService).log(eq("sys_admin"), eq("ADMIN"), eq("ACCOUNT_SUPPORT_UPDATED"), eq("User"), eq(50L), contains("previousValue=false, newValue=true"));

        // Omitted -> preserved as true
        UpdateUserRequest omitReq = UpdateUserRequest.builder()
                .email("w50@pcut.vn").fullName("Updated Name").role(Role.USER).dealerId(10L).enabled(true).build();
        UserResponse afterOmit = userService.updateUser(50L, omitReq);
        assertThat(afterOmit.isAccountSupport()).isTrue();

        // true -> false
        UpdateUserRequest disableReq = UpdateUserRequest.builder()
                .email("w50@pcut.vn").role(Role.USER).dealerId(10L).enabled(true).accountSupport(false).build();
        UserResponse afterDisable = userService.updateUser(50L, disableReq);
        assertThat(afterDisable.isAccountSupport()).isFalse();
        verify(auditLogService).log(eq("sys_admin"), eq("ADMIN"), eq("ACCOUNT_SUPPORT_UPDATED"), eq("User"), eq(50L), contains("previousValue=true, newValue=false"));
    }

    @Test
    @DisplayName("AGENT and USER cannot modify accountSupport")
    void agentAndUser_CannotModifyAccountSupport() {
        User target = User.builder()
                .id(51L).username("worker51").email("w51@pcut.vn").role(Role.USER)
                .dealer(dealer).enabled(true).accountSupport(false).build();
        when(userRepository.findById(51L)).thenReturn(Optional.of(target));

        // AGENT create with accountSupport = true
        mockCaller(agentActor);
        CreateUserRequest agentCreate = CreateUserRequest.builder()
                .username("agent_try_support").email("ats@pcut.vn").password("pcut2026")
                .role(Role.USER).accountSupport(true).build();
        assertThatThrownBy(() -> userService.createUser(agentCreate))
                .isInstanceOf(ForbiddenException.class);

        // AGENT update with accountSupport = true
        UpdateUserRequest agentUpdate = UpdateUserRequest.builder()
                .email("w51@pcut.vn").accountSupport(true).build();
        assertThatThrownBy(() -> userService.updateUser(51L, agentUpdate))
                .isInstanceOf(ForbiddenException.class);

        // USER create/update
        mockCaller(regularActor);
        assertThatThrownBy(() -> userService.createUser(agentCreate))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> userService.updateUser(51L, agentUpdate))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    @DisplayName("Role upgrade to ADMIN automatically resets accountSupport to false")
    void roleUpgradeToAdmin_ResetsAccountSupportFalse() {
        mockCaller(adminActor);
        User supportUser = User.builder()
                .id(60L).username("sup60").email("sup60@pcut.vn").role(Role.USER)
                .dealer(dealer).enabled(true).accountSupport(true).keycloakUserId("kc-60").build();
        when(userRepository.findById(60L)).thenReturn(Optional.of(supportUser));

        UpdateUserRoleRequest roleReq = UpdateUserRoleRequest.builder()
                .role(Role.ADMIN)
                .newPassword("AdminUpgrade123!")
                .build();

        UserResponse res = userService.updateUserRole(60L, roleReq);
        assertThat(res.getRole()).isEqualTo(Role.ADMIN);
        assertThat(res.isAccountSupport()).isFalse();
        assertThat(supportUser.isAccountSupport()).isFalse();
    }

    @Test
    @DisplayName("UserMapper & InternalUserResponse serialize accountSupport accurately including false")
    void mapperAndInternalDto_SerializeBooleanAccurately() throws Exception {
        User uSupport = User.builder().id(11L).username("s11").email("s11@pcut.vn").role(Role.USER).accountSupport(true).build();
        User uRegular = User.builder().id(12L).username("r12").email("r12@pcut.vn").role(Role.USER).accountSupport(false).build();
        User uAdmin = User.builder().id(13L).username("a13").email("a13@pcut.vn").role(Role.ADMIN).accountSupport(true).build();

        UserResponse rSupport = userMapper.toUserResponse(uSupport);
        UserSummaryResponse sSupport = userMapper.toUserSummaryResponse(uSupport);
        UserResponse rAdmin = userMapper.toUserResponse(uAdmin);

        assertThat(rSupport.isAccountSupport()).isTrue();
        assertThat(sSupport.isAccountSupport()).isTrue();
        assertThat(rAdmin.isAccountSupport()).isFalse();

        InternalUserResponse internalFalse = new InternalUserResponse(12L, "r12", "Regular", 10L, "Dealer Ten", "USER", null, false, true, 360, false);
        InternalLoginResponse loginResp = new InternalLoginResponse("acc", "ref", "Bearer", 3600L, internalFalse);
        String json = objectMapper.writeValueAsString(loginResp);
        JsonNode root = objectMapper.readTree(json);

        assertThat(root.path("user").has("accountSupport")).isTrue();
        assertThat(root.path("user").path("accountSupport").isBoolean()).isTrue();
        assertThat(root.path("user").path("accountSupport").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("Strict JSON deserialization rejects null or string values for accountSupport")
    void strictJsonContract_RejectsNullAndStringAccountSupport() throws Exception {
        CreateUserRequest nullReq = objectMapper.readValue("""
                {
                  "username": "u_null",
                  "email": "u_null@pcut.vn",
                  "password": "pcut2026",
                  "role": "USER",
                  "dealerId": 10,
                  "accountSupport": null
                }
                """, CreateUserRequest.class);
        assertThat(nullReq.isAccountSupportExplicitlyNull()).isTrue();

        assertThatThrownBy(() -> objectMapper.readValue("""
                {
                  "username": "u_str",
                  "email": "u_str@pcut.vn",
                  "password": "pcut2026",
                  "role": "USER",
                  "dealerId": 10,
                  "accountSupport": "yes"
                }
                """, CreateUserRequest.class))
                .isInstanceOf(Exception.class);

        assertThatThrownBy(() -> objectMapper.readValue("""
                {
                  "email": "u_str@pcut.vn",
                  "accountSupport": "true"
                }
                """, UpdateUserRequest.class))
                .isInstanceOf(Exception.class);
    }

    @Test
    @DisplayName("updateAccountSupport: ADMIN toggles USER and AGENT cleanly, rejects ADMIN/AGENT/null")
    void updateAccountSupport_InlinePatchUnitRules() {
        User targetUser = User.builder()
                .id(71L)
                .username("worker71")
                .email("w71@pcut.vn")
                .role(Role.USER)
                .dealer(dealer)
                .allocatedDays(90)
                .expirationDate(LocalDate.now().plusDays(90))
                .enabled(true)
                .accountSupport(false)
                .build();

        User targetAgent = User.builder()
                .id(72L)
                .username("agent72")
                .email("a72@pcut.vn")
                .role(Role.AGENT)
                .dealer(dealer)
                .enabled(true)
                .accountSupport(false)
                .build();

        User targetAdmin = User.builder()
                .id(73L)
                .username("admin73")
                .email("adm73@pcut.vn")
                .role(Role.ADMIN)
                .enabled(true)
                .accountSupport(false)
                .build();

        when(currentUserService.isAdmin()).thenReturn(true);
        when(currentUserService.getCurrentUser()).thenReturn(adminActor);
        when(userRepository.findById(71L)).thenReturn(Optional.of(targetUser));
        when(userRepository.findById(72L)).thenReturn(Optional.of(targetAgent));
        when(userRepository.findById(73L)).thenReturn(Optional.of(targetAdmin));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        // 1. Toggle USER true -> preserves all other fields & logs audit
        AccountSupportResponse resp1 = userService.updateAccountSupport(71L, true);
        assertThat(resp1.getId()).isEqualTo(71L);
        assertThat(resp1.isAccountSupport()).isTrue();
        assertThat(targetUser.getAllocatedDays()).isEqualTo(90);
        assertThat(targetUser.getRole()).isEqualTo(Role.USER);
        verify(auditLogService).log(eq("sys_admin"), eq("ADMIN"), eq("ACCOUNT_SUPPORT_UPDATED"), eq("User"), eq(71L),
                contains("previousValue=false, newValue=true"));

        // 2. Toggle AGENT true -> allowed
        AccountSupportResponse resp2 = userService.updateAccountSupport(72L, true);
        assertThat(resp2.isAccountSupport()).isTrue();

        // 3. Reject marking ADMIN -> 400 ADMIN_ACCOUNT_SUPPORT_NOT_ALLOWED
        assertThatThrownBy(() -> userService.updateAccountSupport(73L, true))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo(ErrorCodes.ADMIN_ACCOUNT_SUPPORT_NOT_ALLOWED));

        // 4. Reject null -> 400 INVALID_ACCOUNT_SUPPORT
        assertThatThrownBy(() -> userService.updateAccountSupport(71L, null))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo(ErrorCodes.INVALID_ACCOUNT_SUPPORT));

        // 5. Reject non-ADMIN caller -> 403 FORBIDDEN
        when(currentUserService.isAdmin()).thenReturn(false);
        when(currentUserService.isAgent()).thenReturn(true);
        assertThatThrownBy(() -> userService.updateAccountSupport(71L, false))
                .isInstanceOf(ForbiddenException.class);
    }
}
