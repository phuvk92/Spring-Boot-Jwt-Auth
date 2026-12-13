package com.example.svgmanager.service;

import com.example.svgmanager.dto.request.CreateUserRequest;
import com.example.svgmanager.dto.response.UserResponse;
import com.example.svgmanager.entity.Dealer;
import com.example.svgmanager.entity.DealerPackageHistory;
import com.example.svgmanager.entity.Role;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.exception.BadRequestException;
import com.example.svgmanager.mapper.UserMapper;
import com.example.svgmanager.repository.DealerPackageHistoryRepository;
import com.example.svgmanager.repository.DealerRepository;
import com.example.svgmanager.repository.SvgFileRepository;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.security.CurrentUserService;
import com.example.svgmanager.service.impl.UserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserCustomExpirationTest {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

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
    private DealerPackageHistoryRepository dealerPackageHistoryRepository;

    private UserServiceImpl userService;
    private User admin;
    private Dealer dealer;

    @BeforeEach
    void setUp() {
        userService = new UserServiceImpl(
                userRepository,
                dealerRepository,
                svgFileRepository,
                new UserMapper(),
                currentUserService,
                keycloakUserService,
                userDeviceService,
                null,
                dealerPackageHistoryRepository
        );
        // Fixed business date: 2026-12-13 10:00:00 +07:00 (Asia/Ho_Chi_Minh)
        setFixedBusinessDate(2026, 12, 13);

        admin = User.builder()
                .id(1L)
                .username("admin")
                .role(Role.ADMIN)
                .enabled(true)
                .build();

        dealer = Dealer.builder()
                .id(10L)
                .code("DL10")
                .name("Đại lý Test")
                .status("ACTIVE")
                .maxAccounts(10)
                .totalAllocatedDays(1000)
                .usedAllocatedDays(0)
                .packageStartDate(LocalDate.of(2026, 12, 1))
                .packageExpiryDate(LocalDate.of(2028, 12, 31))
                .packageStatus("ACTIVE")
                .deleted(false)
                .build();

        lenient().when(currentUserService.getCurrentUser()).thenReturn(admin);
        lenient().when(currentUserService.isAdmin()).thenReturn(true);
        lenient().when(currentUserService.isAgent()).thenReturn(false);
        lenient().when(dealerRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(dealer));
        lenient().when(dealerRepository.countActiveUserAccountsByDealerId(10L)).thenReturn(0L);
        lenient().when(keycloakUserService.createUser(any(), any(), any(), any(), anyBoolean(), any())).thenReturn("kc-custom-1");
        lenient().when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) u.setId(900L);
            return u;
        });
    }

    private void setFixedBusinessDate(int year, int month, int day) {
        Instant instant = LocalDate.of(year, month, day).atTime(10, 0).atZone(VN_ZONE).toInstant();
        Clock clock = Clock.fixed(instant, VN_ZONE);
        try {
            var method = UserServiceImpl.class.getDeclaredMethod("setBusinessClock", Clock.class);
            method.setAccessible(true);
            method.invoke(userService, clock);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    @DisplayName("Admin Tùy chỉnh 13/12/2026 -> 23/12/2026: dù FE gửi nhầm allocatedDays=360, BE tính lại 10 ngày & trừ đúng 10 ngày")
    void createUser_CustomExpiration_OverridesMismatchedAllocatedDays_10Days() {
        CreateUserRequest req = CreateUserRequest.builder()
                .username("custom_10d")
                .email("custom_10d@test.com")
                .password("Password123!")
                .role(Role.USER)
                .dealerId(10L)
                .allocatedDays(360) // stale/mismatched from frontend
                .expirationDate(LocalDate.of(2026, 12, 23))
                .build();

        UserResponse res = userService.createUser(req);

        assertThat(res.getExpirationDate()).isEqualTo(LocalDate.of(2026, 12, 23));
        assertThat(res.getAllocatedDays()).isEqualTo(10);
        assertThat(dealer.getUsedAllocatedDays()).isEqualTo(10);
        assertThat(dealer.getRemainingAllocatedDays()).isEqualTo(990);

        ArgumentCaptor<DealerPackageHistory> historyCaptor = ArgumentCaptor.forClass(DealerPackageHistory.class);
        verify(dealerPackageHistoryRepository).save(historyCaptor.capture());
        assertThat(historyCaptor.getValue().getChangeDays()).isEqualTo(10);
    }

    @Test
    @DisplayName("Admin Tùy chỉnh qua tháng/năm: 13/12/2026 -> 13/01/2027 = 31 ngày, 13/12/2027 = 365 ngày")
    void createUser_CustomExpiration_CrossMonthAndYear() {
        CreateUserRequest req31 = CreateUserRequest.builder()
                .username("custom_31d")
                .email("custom_31d@test.com")
                .password("Password123!")
                .role(Role.USER)
                .dealerId(10L)
                .expirationDate(LocalDate.of(2027, 1, 13))
                .build();

        UserResponse res31 = userService.createUser(req31);
        assertThat(res31.getExpirationDate()).isEqualTo(LocalDate.of(2027, 1, 13));
        assertThat(res31.getAllocatedDays()).isEqualTo(31);
        assertThat(dealer.getUsedAllocatedDays()).isEqualTo(31);

        CreateUserRequest req365 = CreateUserRequest.builder()
                .username("custom_365d")
                .email("custom_365d@test.com")
                .password("Password123!")
                .role(Role.USER)
                .dealerId(10L)
                .expirationDate(LocalDate.of(2027, 12, 13))
                .build();

        UserResponse res365 = userService.createUser(req365);
        assertThat(res365.getExpirationDate()).isEqualTo(LocalDate.of(2027, 12, 13));
        assertThat(res365.getAllocatedDays()).isEqualTo(365);
        assertThat(dealer.getUsedAllocatedDays()).isEqualTo(396);
    }

    @Test
    @DisplayName("Năm nhuận: 01/02/2028 -> 01/03/2028 = 29 ngày")
    void createUser_CustomExpiration_LeapYearFebruary() {
        setFixedBusinessDate(2028, 2, 1);

        CreateUserRequest req = CreateUserRequest.builder()
                .username("custom_leap")
                .email("custom_leap@test.com")
                .password("Password123!")
                .role(Role.USER)
                .dealerId(10L)
                .expirationDate(LocalDate.of(2028, 3, 1))
                .build();

        UserResponse res = userService.createUser(req);
        assertThat(res.getExpirationDate()).isEqualTo(LocalDate.of(2028, 3, 1));
        assertThat(res.getAllocatedDays()).isEqualTo(29);
        assertThat(dealer.getUsedAllocatedDays()).isEqualTo(29);
    }

    @Test
    @DisplayName("Ngày hết hạn trực tiếp bằng ngày hiện tại (0 ngày) -> bị từ chối")
    void createUser_CustomExpiration_SameAsToday_ThrowsBadRequest() {
        CreateUserRequest req = CreateUserRequest.builder()
                .username("custom_zero")
                .email("custom_zero@test.com")
                .password("Password123!")
                .role(Role.USER)
                .dealerId(10L)
                .expirationDate(LocalDate.of(2026, 12, 13))
                .build();

        assertThatThrownBy(() -> userService.createUser(req))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("ALLOCATED_DAYS_MUST_BE_POSITIVE"));

        verify(keycloakUserService, never()).createUser(any(), any(), any(), any(), anyBoolean(), any());
        assertThat(dealer.getUsedAllocatedDays()).isEqualTo(0);
    }

    @Test
    @DisplayName("Quỹ đại lý vừa đủ (còn 10 ngày, tùy chỉnh 10 ngày) -> thành công")
    void createUser_CustomExpiration_ExactRemainingPool_Success() {
        dealer.setUsedAllocatedDays(990); // 10 remaining

        CreateUserRequest req = CreateUserRequest.builder()
                .username("custom_exact")
                .email("custom_exact@test.com")
                .password("Password123!")
                .role(Role.USER)
                .dealerId(10L)
                .expirationDate(LocalDate.of(2026, 12, 23))
                .build();

        UserResponse res = userService.createUser(req);
        assertThat(res.getAllocatedDays()).isEqualTo(10);
        assertThat(dealer.getUsedAllocatedDays()).isEqualTo(1000);
        assertThat(dealer.getRemainingAllocatedDays()).isEqualTo(0);
    }

    @Test
    @DisplayName("Quỹ đại lý không đủ (còn 9 ngày, tùy chỉnh 10 ngày) -> từ chối trước khi tạo Keycloak")
    void createUser_CustomExpiration_InsufficientPool_ThrowsBadRequest() {
        dealer.setUsedAllocatedDays(991); // 9 remaining

        CreateUserRequest req = CreateUserRequest.builder()
                .username("custom_over")
                .email("custom_over@test.com")
                .password("Password123!")
                .role(Role.USER)
                .dealerId(10L)
                .allocatedDays(5) // even if frontend lied and sent 5, backend recalculates 10 > 9
                .expirationDate(LocalDate.of(2026, 12, 23))
                .build();

        assertThatThrownBy(() -> userService.createUser(req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Quỹ ngày còn lại của đại lý không đủ (còn lại: 9 ngày, yêu cầu: 10 ngày)");

        verify(keycloakUserService, never()).createUser(any(), any(), any(), any(), anyBoolean(), any());
        assertThat(dealer.getUsedAllocatedDays()).isEqualTo(991);
    }

    @Test
    @DisplayName("UTC vs UTC+7 boundary: 2026-12-12 20:00 UTC (2026-12-13 03:00 Asia/Ho_Chi_Minh) dùng đúng ngày 13/12")
    void createUser_CustomExpiration_UsesBusinessTimezoneNearMidnight() {
        Instant nearMidnightUtc = Instant.parse("2026-12-12T20:00:00Z"); // 2026-12-13 03:00+07:00
        Clock clock = Clock.fixed(nearMidnightUtc, VN_ZONE);
        try {
            var method = UserServiceImpl.class.getDeclaredMethod("setBusinessClock", Clock.class);
            method.setAccessible(true);
            method.invoke(userService, clock);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        CreateUserRequest req = CreateUserRequest.builder()
                .username("custom_tz")
                .email("custom_tz@test.com")
                .password("Password123!")
                .role(Role.USER)
                .dealerId(10L)
                .expirationDate(LocalDate.of(2026, 12, 23))
                .build();

        UserResponse res = userService.createUser(req);
        // 2026-12-23 - 2026-12-13 = 10 days (not 11 days from UTC 2026-12-12)
        assertThat(res.getAllocatedDays()).isEqualTo(10);
        assertThat(res.getExpirationDate()).isEqualTo(LocalDate.of(2026, 12, 23));
    }
}
