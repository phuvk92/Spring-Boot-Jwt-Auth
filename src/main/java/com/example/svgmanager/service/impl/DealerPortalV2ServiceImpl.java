package com.example.svgmanager.service.impl;

import com.example.svgmanager.dto.response.DealerCutQuotaResponse;
import com.example.svgmanager.dto.response.DealerPackageResponse;
import com.example.svgmanager.dto.response.DealerPlanV2Response;
import com.example.svgmanager.dto.response.DealerPortalLibraryV2Response;
import com.example.svgmanager.dto.response.DealerPortalLibraryV2Response.LibraryItem;
import com.example.svgmanager.dto.response.DealerPortalOverviewV2Response;
import com.example.svgmanager.dto.response.DealerPortalOverviewV2Response.DailyOutputPoint;
import com.example.svgmanager.dto.response.DealerPortalOverviewV2Response.DealerInfo;
import com.example.svgmanager.dto.response.DealerPortalOverviewV2Response.KpiSummary;
import com.example.svgmanager.dto.response.DealerPortalOverviewV2Response.LicenseInfo;
import com.example.svgmanager.dto.response.DealerPortalOverviewV2Response.OverviewAlert;
import com.example.svgmanager.dto.response.DealerPortalOverviewV2Response.WorkerOutputStat;
import com.example.svgmanager.dto.response.DealerPortalReportV2Response;
import com.example.svgmanager.dto.response.DealerPortalReportV2Response.ErrorCauseStat;
import com.example.svgmanager.dto.response.DealerPortalReportV2Response.TopVehicleStat;
import com.example.svgmanager.dto.response.DealerPortalWorkersV2Response;
import com.example.svgmanager.dto.response.DealerPortalWorkersV2Response.WorkerSummary;
import com.example.svgmanager.dto.response.PageResponse;
import com.example.svgmanager.dto.response.SystemDeviceResponse;
import com.example.svgmanager.dto.response.UserResponse;
import com.example.svgmanager.entity.CutJob;
import com.example.svgmanager.entity.CutOutcome;
import com.example.svgmanager.entity.Dealer;
import com.example.svgmanager.entity.DealerPackageHistory;
import com.example.svgmanager.entity.DeviceStatus;
import com.example.svgmanager.entity.Role;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.entity.UserDevice;
import com.example.svgmanager.entity.v2.UserSvgFileV2;
import com.example.svgmanager.exception.ErrorCodes;
import com.example.svgmanager.exception.ForbiddenException;
import com.example.svgmanager.mapper.UserMapper;
import com.example.svgmanager.repository.CutJobRepository;
import com.example.svgmanager.repository.CutJobSpecification;
import com.example.svgmanager.repository.DealerCutQuotaRepository;
import com.example.svgmanager.repository.DealerPackageHistoryRepository;
import com.example.svgmanager.repository.DealerRepository;
import com.example.svgmanager.repository.SvgFileRepository;
import com.example.svgmanager.repository.UserDeviceRepository;
import com.example.svgmanager.repository.UserRepository;
import com.example.svgmanager.repository.internal.v2.UserSvgFileV2Repository;
import com.example.svgmanager.repository.internal.v2.UserSvgFileV2Specification;
import com.example.svgmanager.security.CurrentUserService;
import com.example.svgmanager.service.DealerPortalV2Service;
import com.example.svgmanager.service.DealerService;
import com.example.svgmanager.service.DeviceManagementService;
import com.example.svgmanager.service.KeycloakSessionService;
import com.example.svgmanager.service.KeycloakSessionService.SessionSnapshot;
import com.example.svgmanager.service.impl.SessionPresenceEvaluator.UserEvaluation;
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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class DealerPortalV2ServiceImpl implements DealerPortalV2Service {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MM/yyyy");
    private static final Set<String> ALLOWED_WORKER_SORT_FIELDS = Set.of(
            "createdAt", "username", "fullName", "email", "expirationDate", "lastLoginAt", "enabled", "allocatedDays", "id"
    );

    private final CurrentUserService currentUserService;
    private final DealerRepository dealerRepository;
    private final UserRepository userRepository;
    private final UserDeviceRepository userDeviceRepository;
    private final CutJobRepository cutJobRepository;
    private final DealerCutQuotaRepository dealerCutQuotaRepository;
    private final DealerPackageHistoryRepository dealerPackageHistoryRepository;
    private final DealerService dealerService;
    private final DeviceManagementService deviceManagementService;
    private final UserMapper userMapper;
    private final SvgFileRepository svgFileRepository;
    private final UserSvgFileV2Repository userSvgFileV2Repository;
    private final KeycloakSessionService keycloakSessionService;
    private final SessionPresenceEvaluator sessionPresenceEvaluator;
    private final int defaultMaxDevices;
    private final Clock clock;

    public DealerPortalV2ServiceImpl(
            CurrentUserService currentUserService,
            DealerRepository dealerRepository,
            UserRepository userRepository,
            UserDeviceRepository userDeviceRepository,
            CutJobRepository cutJobRepository,
            DealerCutQuotaRepository dealerCutQuotaRepository,
            DealerPackageHistoryRepository dealerPackageHistoryRepository,
            DealerService dealerService,
            DeviceManagementService deviceManagementService,
            UserMapper userMapper,
            SvgFileRepository svgFileRepository,
            UserSvgFileV2Repository userSvgFileV2Repository,
            KeycloakSessionService keycloakSessionService,
            SessionPresenceEvaluator sessionPresenceEvaluator,
            @Value("${app.device.max-per-user:1}") int defaultMaxDevices
    ) {
        this.currentUserService = currentUserService;
        this.dealerRepository = dealerRepository;
        this.userRepository = userRepository;
        this.userDeviceRepository = userDeviceRepository;
        this.cutJobRepository = cutJobRepository;
        this.dealerCutQuotaRepository = dealerCutQuotaRepository;
        this.dealerPackageHistoryRepository = dealerPackageHistoryRepository;
        this.dealerService = dealerService;
        this.deviceManagementService = deviceManagementService;
        this.userMapper = userMapper;
        this.svgFileRepository = svgFileRepository;
        this.userSvgFileV2Repository = userSvgFileV2Repository;
        this.keycloakSessionService = keycloakSessionService;
        this.sessionPresenceEvaluator = sessionPresenceEvaluator;
        this.defaultMaxDevices = Math.max(1, defaultMaxDevices);
        this.clock = Clock.systemUTC();
    }

    @Override
    @Transactional(readOnly = true)
    public DealerPortalOverviewV2Response getOverview() {
        Dealer dealer = requireAgentDealer();
        LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
        LocalDate yesterday = today.minusDays(1);
        LocalDate chartStartDate = today.minusDays(13);
        LocalDate monthStartDate = today.withDayOfMonth(1);
        LocalDate queryStartDate = chartStartDate.isBefore(monthStartDate) ? chartStartDate : monthStartDate;

        DealerPackageResponse pkg = dealerService.getDealerPackage(dealer.getId());
        List<User> dealerUsers = userRepository.findAllByDealerIdAndDeletedFalseOrderByCreatedAtDesc(dealer.getId());
        List<UserDevice> allDealerDevices = userDeviceRepository.findAllNonDeletedUsersDevicesByDealerId(dealer.getId());

        Map<Long, List<UserDevice>> devicesByUser = new HashMap<>();
        long activatedDevices = 0;
        for (UserDevice device : allDealerDevices) {
            if (device.getUser() != null && device.getUser().getId() != null) {
                devicesByUser.computeIfAbsent(device.getUser().getId(), ignored -> new ArrayList<>()).add(device);
            }
            if (device.getStatus() == DeviceStatus.ACTIVE) {
                activatedDevices++;
            }
        }

        int maxTotalDevices = 0;
        long totalWorkers = 0;
        long activeWorkers = 0;
        long onlineWorkers = 0;
        long expiringSoonWorkers = 0;
        long expiredWorkers = 0;
        boolean presenceVerified = false;

        SessionSnapshot snapshot = keycloakSessionService != null
                ? keycloakSessionService.getSnapshot()
                : SessionSnapshot.unverified(LocalDateTime.now(ZoneOffset.UTC));
        presenceVerified = snapshot.verified();

        for (User u : dealerUsers) {
            if (u.getRole() == Role.USER) {
                int maxDev = (u.getMaxDevices() != null && u.getMaxDevices() > 0) ? u.getMaxDevices() : defaultMaxDevices;
                maxTotalDevices += maxDev;
                totalWorkers++;
                boolean accountExpired = u.isExpired(today);
                if (u.isEnabled() && !accountExpired) {
                    activeWorkers++;
                }
                if (accountExpired) {
                    expiredWorkers++;
                } else if (u.getExpirationDate() != null && !u.getExpirationDate().isAfter(today.plusDays(7))) {
                    expiringSoonWorkers++;
                }
                if (sessionPresenceEvaluator != null) {
                    UserEvaluation eval = sessionPresenceEvaluator.evaluateUser(
                            u,
                            devicesByUser.getOrDefault(u.getId(), Collections.emptyList()),
                            snapshot
                    );
                    if ("ONLINE".equalsIgnoreCase(eval.presenceStatus())) {
                        onlineWorkers++;
                    }
                }
            }
        }

        List<CutJob> recentJobs = cutJobRepository.findAll(
                CutJobSpecification.filter(
                        dealer.getId(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        queryStartDate.atStartOfDay(),
                        today.plusDays(1).atStartOfDay()
                ),
                Sort.by(Sort.Direction.DESC, "cutAt")
        );

        Map<LocalDate, DailyBucket> dailyBuckets = new LinkedHashMap<>();
        for (int i = 0; i < 14; i++) {
            LocalDate d = chartStartDate.plusDays(i);
            dailyBuckets.put(d, new DailyBucket());
        }

        long yesterdayJobs = 0;
        long todayJobs = 0;
        long total14 = 0;
        long error14 = 0;
        BigDecimal monthFilmMeters = BigDecimal.ZERO;
        long monthJobsWithMeters = 0;

        Map<String, WorkerAccumulator> workerAgg = new HashMap<>();
        Map<String, User> userByUsername = new HashMap<>();
        for (User u : dealerUsers) {
            if (StringUtils.hasText(u.getUsername())) {
                userByUsername.put(u.getUsername().trim().toLowerCase(Locale.ROOT), u);
            }
        }

        for (CutJob job : recentJobs) {
            LocalDateTime cutAt = job.getCutAt();
            if (cutAt == null) {
                continue;
            }
            LocalDate jobDate = cutAt.toLocalDate();
            boolean isError = isErrorOutcome(job.getOutcome());

            if (!jobDate.isBefore(chartStartDate) && !jobDate.isAfter(today)) {
                total14++;
                if (isError) {
                    error14++;
                }
                DailyBucket bucket = dailyBuckets.get(jobDate);
                if (bucket != null) {
                    bucket.total++;
                    if (isError) {
                        bucket.error++;
                    } else {
                        bucket.completed++;
                    }
                }
            }

            if (jobDate.equals(yesterday)) {
                yesterdayJobs++;
            } else if (jobDate.equals(today)) {
                todayJobs++;
            }

            if (!jobDate.isBefore(monthStartDate) && !jobDate.isAfter(today)) {
                if (job.getFilmUsageMeters() != null) {
                    monthFilmMeters = monthFilmMeters.add(job.getFilmUsageMeters());
                    monthJobsWithMeters++;
                }
                String uname = resolveJobUsername(job);
                String key = uname.toLowerCase(Locale.ROOT);
                User linked = job.getUser() != null ? job.getUser() : userByUsername.get(key);
                WorkerAccumulator acc = workerAgg.computeIfAbsent(
                        key,
                        ignored -> new WorkerAccumulator(
                                linked != null ? linked.getId() : null,
                                uname,
                                linked != null && StringUtils.hasText(linked.getFullName()) ? linked.getFullName() : uname
                        )
                );
                acc.total++;
                if (isError) {
                    acc.error++;
                }
                if (job.getFilmUsageMeters() != null) {
                    acc.hasFilmMeters = true;
                    acc.filmMeters = acc.filmMeters.add(job.getFilmUsageMeters());
                }
                if (acc.lastCutAt == null || cutAt.isAfter(acc.lastCutAt)) {
                    acc.lastCutAt = cutAt;
                }
            }
        }

        List<DailyOutputPoint> dailyOutput = new ArrayList<>(14);
        int maxDailyJobs = 0;
        for (Map.Entry<LocalDate, DailyBucket> entry : dailyBuckets.entrySet()) {
            DailyBucket b = entry.getValue();
            maxDailyJobs = Math.max(maxDailyJobs, (int) b.total);
            dailyOutput.add(new DailyOutputPoint(
                    entry.getKey().toString(),
                    String.valueOf(entry.getKey().getDayOfMonth()),
                    b.total,
                    b.completed,
                    b.error
            ));
        }

        Double errorRatePercent = total14 > 0 ? round1(error14 * 100.0 / total14) : null;

        List<WorkerOutputStat> workerStats = workerAgg.values().stream()
                .sorted(Comparator.comparingLong((WorkerAccumulator a) -> a.total).reversed()
                        .thenComparing(a -> a.fullName, String.CASE_INSENSITIVE_ORDER))
                .limit(10)
                .map(a -> new WorkerOutputStat(
                        a.userId,
                        a.username,
                        a.fullName,
                        a.total,
                        a.error,
                        a.total > 0 ? round1(a.error * 100.0 / a.total) : null,
                        a.lastCutAt,
                        a.hasFilmMeters ? a.filmMeters.setScale(1, RoundingMode.HALF_UP) : null
                ))
                .toList();

        Long daysRemaining = computeDaysRemaining(dealer.getPackageExpiryDate(), today);
        List<OverviewAlert> alerts = buildOverviewAlerts(
                dealer, pkg, daysRemaining, expiringSoonWorkers, expiredWorkers, error14
        );

        DealerInfo dealerInfo = new DealerInfo(
                dealer.getId(),
                dealer.getCode(),
                dealer.getName(),
                dealer.getPlan(),
                dealer.getStatus(),
                dealer.getPackageStatus(),
                dealer.getPackageExpiryDate(),
                daysRemaining,
                dealer.isPackageExpired(),
                StringUtils.hasText(dealer.getLogoStorageKey()),
                dealer.getLogoVersion() != null ? dealer.getLogoVersion() : 0L
        );

        LicenseInfo licenseInfo = new LicenseInfo(
                pkg.getCreatedAccounts() != null ? pkg.getCreatedAccounts() : 0,
                pkg.getMaxAccounts() != null ? pkg.getMaxAccounts() : 0,
                pkg.getRemainingAccounts() != null ? pkg.getRemainingAccounts() : 0,
                pkg.getTotalAllocatedDays() != null ? pkg.getTotalAllocatedDays() : 0,
                pkg.getUsedAllocatedDays() != null ? pkg.getUsedAllocatedDays() : 0,
                pkg.getRemainingAllocatedDays() != null ? pkg.getRemainingAllocatedDays() : 0,
                activatedDevices,
                maxTotalDevices
        );

        BigDecimal effectiveMonthFilm = monthJobsWithMeters > 0
                ? monthFilmMeters.setScale(1, RoundingMode.HALF_UP)
                : null;
        BigDecimal effectiveAvgFilm = monthJobsWithMeters > 0
                ? monthFilmMeters.divide(BigDecimal.valueOf(monthJobsWithMeters), 1, RoundingMode.HALF_UP)
                : null;

        KpiSummary kpis = new KpiSummary(
                yesterdayJobs,
                todayJobs,
                total14,
                error14,
                errorRatePercent,
                activeWorkers,
                totalWorkers,
                onlineWorkers,
                presenceVerified,
                effectiveMonthFilm,
                effectiveAvgFilm
        );

        String chartRangeLabel = "14 ngày gần nhất (" + chartStartDate.format(DateTimeFormatter.ofPattern("dd/MM"))
                + " – " + today.format(DateTimeFormatter.ofPattern("dd/MM")) + ")";
        String workerPeriodLabel = "Tháng " + today.format(MONTH_LABEL);

        return new DealerPortalOverviewV2Response(
                dealerInfo,
                licenseInfo,
                kpis,
                dailyOutput,
                maxDailyJobs,
                chartRangeLabel,
                alerts,
                workerPeriodLabel,
                workerStats,
                LocalDateTime.now(ZoneOffset.UTC)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public DealerPortalReportV2Response getReport(String period) {
        Dealer dealer = requireAgentDealer();
        LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
        String normalizedPeriod = normalizePeriod(period);

        LocalDate fromDate;
        String periodLabel;
        switch (normalizedPeriod) {
            case "WEEK" -> {
                fromDate = today.minusDays(6);
                periodLabel = "7 ngày gần nhất (" + fromDate.format(DateTimeFormatter.ofPattern("dd/MM"))
                        + " – " + today.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ")";
            }
            case "QUARTER" -> {
                int quarterStartMonth = ((today.getMonthValue() - 1) / 3) * 3 + 1;
                fromDate = LocalDate.of(today.getYear(), quarterStartMonth, 1);
                int quarterNum = (today.getMonthValue() - 1) / 3 + 1;
                periodLabel = "Quý " + quarterNum + "/" + today.getYear();
            }
            default -> {
                normalizedPeriod = "MONTH";
                fromDate = today.withDayOfMonth(1);
                periodLabel = "Tháng " + today.format(MONTH_LABEL);
            }
        }

        List<CutJob> rows = cutJobRepository.findAll(
                CutJobSpecification.filter(
                        dealer.getId(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        fromDate.atStartOfDay(),
                        today.plusDays(1).atStartOfDay()
                ),
                Sort.by(Sort.Direction.DESC, "cutAt")
        );

        long totalJobs = rows.size();
        long completedJobs = 0;
        long recutJobs = 0;
        long misalignedJobs = 0;
        long totalCutsConsumed = 0;
        BigDecimal totalMeters = BigDecimal.ZERO;
        boolean hasMeters = false;

        Set<String> uniqueVehicles = new LinkedHashSet<>();
        Set<String> uniqueWorkers = new LinkedHashSet<>();
        Map<String, VehicleAccumulator> vehicleCounts = new HashMap<>();
        Map<String, WorkerAccumulator> workerAgg = new HashMap<>();

        List<User> dealerUsers = userRepository.findAllByDealerIdAndDeletedFalseOrderByCreatedAtDesc(dealer.getId());
        Map<String, User> userByUsername = new HashMap<>();
        for (User u : dealerUsers) {
            if (StringUtils.hasText(u.getUsername())) {
                userByUsername.put(u.getUsername().trim().toLowerCase(Locale.ROOT), u);
            }
        }

        for (CutJob row : rows) {
            CutOutcome outcome = row.getOutcome() != null ? row.getOutcome() : CutOutcome.COMPLETED;
            if (outcome == CutOutcome.COMPLETED) {
                completedJobs++;
            } else if (outcome == CutOutcome.RECUT) {
                recutJobs++;
            } else if (outcome == CutOutcome.MISALIGNED) {
                misalignedJobs++;
            }

            totalCutsConsumed += row.getCutsConsumed() != null ? row.getCutsConsumed() : 1;
            if (row.getFilmUsageMeters() != null) {
                hasMeters = true;
                totalMeters = totalMeters.add(row.getFilmUsageMeters());
            }

            if (StringUtils.hasText(row.getVehicleLabel())) {
                String cleanLabel = row.getVehicleLabel().trim();
                String key = cleanLabel.toLowerCase(Locale.ROOT);
                uniqueVehicles.add(key);
                VehicleAccumulator vac = vehicleCounts.computeIfAbsent(key, ignored -> new VehicleAccumulator(cleanLabel));
                vac.count++;
            }

            String uname = resolveJobUsername(row);
            String uKey = uname.toLowerCase(Locale.ROOT);
            uniqueWorkers.add(uKey);
            User linked = row.getUser() != null ? row.getUser() : userByUsername.get(uKey);
            WorkerAccumulator acc = workerAgg.computeIfAbsent(
                    uKey,
                    ignored -> new WorkerAccumulator(
                            linked != null ? linked.getId() : null,
                            uname,
                            linked != null && StringUtils.hasText(linked.getFullName()) ? linked.getFullName() : uname
                    )
            );
            acc.total++;
            if (isErrorOutcome(outcome)) {
                acc.error++;
            }
            if (row.getFilmUsageMeters() != null) {
                acc.hasFilmMeters = true;
                acc.filmMeters = acc.filmMeters.add(row.getFilmUsageMeters());
            }
            if (row.getCutAt() != null && (acc.lastCutAt == null || row.getCutAt().isAfter(acc.lastCutAt))) {
                acc.lastCutAt = row.getCutAt();
            }
        }

        BigDecimal wastedMeters = BigDecimal.ZERO;
        boolean hasWastedMeters = false;
        for (CutJob row : rows) {
            if (isErrorOutcome(row.getOutcome()) && row.getFilmUsageMeters() != null) {
                hasWastedMeters = true;
                wastedMeters = wastedMeters.add(row.getFilmUsageMeters());
            }
        }

        long maxVehicleCount = vehicleCounts.values().stream()
                .mapToLong(v -> v.count)
                .max()
                .orElse(0L);

        List<TopVehicleStat> topModels = vehicleCounts.values().stream()
                .sorted(Comparator.comparingLong((VehicleAccumulator v) -> v.count).reversed()
                        .thenComparing(v -> v.label, String.CASE_INSENSITIVE_ORDER))
                .limit(10)
                .map(v -> new TopVehicleStat(
                        v.label,
                        v.count,
                        maxVehicleCount > 0 ? (int) Math.round(v.count * 100.0 / maxVehicleCount) : 0
                ))
                .toList();

        List<ErrorCauseStat> errorCauses = new ArrayList<>();
        long maxErr = Math.max(misalignedJobs, recutJobs);
        if (misalignedJobs > 0) {
            errorCauses.add(new ErrorCauseStat(
                    "MISALIGNED",
                    "Lệch dao / sai áp lực",
                    misalignedJobs,
                    maxErr > 0 ? (int) Math.round(misalignedJobs * 100.0 / maxErr) : 0,
                    "#C2452D"
            ));
        }
        if (recutJobs > 0) {
            errorCauses.add(new ErrorCauseStat(
                    "RECUT",
                    "Cắt lại / điều chỉnh",
                    recutJobs,
                    maxErr > 0 ? (int) Math.round(recutJobs * 100.0 / maxErr) : 0,
                    "#B4741E"
            ));
        }

        List<WorkerOutputStat> workerBreakdown = workerAgg.values().stream()
                .sorted(Comparator.comparingLong((WorkerAccumulator a) -> a.total).reversed()
                        .thenComparing(a -> a.fullName, String.CASE_INSENSITIVE_ORDER))
                .map(a -> new WorkerOutputStat(
                        a.userId,
                        a.username,
                        a.fullName,
                        a.total,
                        a.error,
                        a.total > 0 ? round1(a.error * 100.0 / a.total) : null,
                        a.lastCutAt,
                        a.hasFilmMeters ? a.filmMeters.setScale(1, RoundingMode.HALF_UP) : null
                ))
                .toList();

        long errorJobs = recutJobs + misalignedJobs;
        Double errorRatePercent = totalJobs > 0 ? round1(errorJobs * 100.0 / totalJobs) : null;
        BigDecimal effectiveWastedMeters = hasWastedMeters
                ? wastedMeters.setScale(1, RoundingMode.HALF_UP)
                : (hasMeters && errorJobs == 0 ? BigDecimal.ZERO : null);

        return new DealerPortalReportV2Response(
                normalizedPeriod,
                periodLabel,
                fromDate,
                today,
                totalJobs,
                completedJobs,
                recutJobs,
                misalignedJobs,
                errorJobs,
                errorRatePercent,
                uniqueVehicles.size(),
                uniqueWorkers.size(),
                totalCutsConsumed,
                hasMeters ? totalMeters.setScale(1, RoundingMode.HALF_UP) : null,
                effectiveWastedMeters,
                topModels,
                errorCauses,
                workerBreakdown,
                LocalDateTime.now(ZoneOffset.UTC)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public DealerPlanV2Response getPlan() {
        Dealer dealer = requireAgentDealer();
        LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
        DealerPackageResponse accountPkg = dealerService.getDealerPackage(dealer.getId());

        List<User> dealerUsers = userRepository.findAllByDealerIdAndRoleAndDeletedFalseOrderByCreatedAtDesc(dealer.getId(), Role.USER);
        int maxTotalDevices = 0;
        for (User u : dealerUsers) {
            int maxDev = (u.getMaxDevices() != null && u.getMaxDevices() > 0) ? u.getMaxDevices() : defaultMaxDevices;
            maxTotalDevices += maxDev;
        }
        long activatedDevices = userDeviceRepository.countByStatusAndDealerId(DeviceStatus.ACTIVE, dealer.getId());

        DealerCutQuotaResponse cutQuota = dealerCutQuotaRepository.findByDealerId(dealer.getId())
                .map(DealerCutQuotaResponse::fromEntity)
                .orElse(null);

        List<DealerPlanV2Response.PackageHistoryItem> history = dealerPackageHistoryRepository
                .findByDealerIdOrderByCreatedAtDesc(dealer.getId(), PageRequest.of(0, 15))
                .getContent()
                .stream()
                .map(this::toHistoryItem)
                .toList();

        return new DealerPlanV2Response(
                dealer.getId(),
                dealer.getCode(),
                dealer.getName(),
                dealer.getPlan(),
                dealer.getDueDate(),
                dealer.getStatus(),
                accountPkg,
                activatedDevices,
                maxTotalDevices,
                computeDaysRemaining(dealer.getPackageExpiryDate(), today),
                cutQuota,
                history
        );
    }

    @Override
    @Transactional(readOnly = true)
    public DealerPortalWorkersV2Response getWorkers(
            String search,
            String status,
            Boolean enabled,
            String expirationStatus,
            int page,
            int size,
            String sortBy,
            String sortDirection
    ) {
        Dealer dealer = requireAgentDealer();
        LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
        LocalDate soonThreshold = today.plusDays(7);

        // Thống kê tổng hợp chỉ tính trên các tài khoản Role.USER thuộc đại lý đang đăng nhập
        List<User> allDealerWorkers = userRepository.findAllByDealerIdAndRoleAndDeletedFalseOrderByCreatedAtDesc(
                dealer.getId(), Role.USER
        );
        long totalWorkers = allDealerWorkers.size();
        long activeWorkers = 0;
        long expiredWorkers = 0;
        long expiringSoonWorkers = 0;
        long lockedWorkers = 0;

        for (User worker : allDealerWorkers) {
            boolean accountExpired = worker.isExpired(today);
            if (!worker.isEnabled()) {
                lockedWorkers++;
            }
            if (worker.isEnabled() && !accountExpired) {
                activeWorkers++;
            }
            if (accountExpired) {
                expiredWorkers++;
            } else if (worker.getExpirationDate() != null && !worker.getExpirationDate().isAfter(soonThreshold)) {
                expiringSoonWorkers++;
            }
        }

        DealerPackageResponse pkg = dealerService.getDealerPackage(dealer.getId());
        WorkerSummary summary = new WorkerSummary(
                totalWorkers,
                activeWorkers,
                expiredWorkers,
                expiringSoonWorkers,
                lockedWorkers,
                pkg.getCreatedAccounts() != null ? pkg.getCreatedAccounts() : (int) totalWorkers,
                pkg.getMaxAccounts() != null ? pkg.getMaxAccounts() : 0,
                pkg.getRemainingAccounts() != null ? pkg.getRemainingAccounts() : 0
        );

        String normalizedStatus = StringUtils.hasText(status) ? status.trim().toUpperCase(Locale.ROOT) : "ALL";
        String cleanSearch = StringUtils.hasText(search) ? search.trim().toLowerCase(Locale.ROOT) : null;

        // Lọc bắt buộc theo đại lý và Role.USER ngay tại tầng Specification trước tìm kiếm, sắp xếp và phân trang
        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.or(cb.isNull(root.get("deleted")), cb.isFalse(root.get("deleted"))));
            predicates.add(cb.equal(root.get("dealer").get("id"), dealer.getId()));
            predicates.add(cb.equal(root.get("role"), Role.USER));

            if (cleanSearch != null) {
                String pattern = "%" + cleanSearch + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("username")), pattern),
                        cb.like(cb.lower(root.get("fullName")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern),
                        cb.like(cb.lower(root.get("phone")), pattern)
                ));
            }

            switch (normalizedStatus) {
                case "ACTIVE" -> {
                    predicates.add(cb.isTrue(root.get("enabled")));
                    predicates.add(cb.or(
                            cb.isNull(root.get("expirationDate")),
                            cb.greaterThanOrEqualTo(root.get("expirationDate"), today)
                    ));
                }
                case "EXPIRED" -> predicates.add(cb.and(
                        cb.isNotNull(root.get("expirationDate")),
                        cb.lessThan(root.get("expirationDate"), today)
                ));
                case "EXPIRING_SOON" -> predicates.add(cb.and(
                        cb.isTrue(root.get("enabled")),
                        cb.isNotNull(root.get("expirationDate")),
                        cb.greaterThanOrEqualTo(root.get("expirationDate"), today),
                        cb.lessThanOrEqualTo(root.get("expirationDate"), soonThreshold)
                ));
                case "LOCKED" -> predicates.add(cb.isFalse(root.get("enabled")));
                default -> {
                    if (enabled != null) {
                        predicates.add(cb.equal(root.get("enabled"), enabled));
                    }
                    if (StringUtils.hasText(expirationStatus)) {
                        switch (expirationStatus.trim().toUpperCase(Locale.ROOT)) {
                            case "EXPIRED" -> predicates.add(cb.and(
                                    cb.isNotNull(root.get("expirationDate")),
                                    cb.lessThan(root.get("expirationDate"), today)
                            ));
                            case "VALID", "ACTIVE", "NOT_EXPIRED" -> predicates.add(cb.or(
                                    cb.isNull(root.get("expirationDate")),
                                    cb.greaterThanOrEqualTo(root.get("expirationDate"), today)
                            ));
                            case "NO_EXPIRATION" -> predicates.add(cb.isNull(root.get("expirationDate")));
                            default -> {
                            }
                        }
                    }
                }
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        String validSortBy = (StringUtils.hasText(sortBy) && ALLOWED_WORKER_SORT_FIELDS.contains(sortBy.trim()))
                ? sortBy.trim()
                : "createdAt";
        Sort.Direction direction = "ASC".equalsIgnoreCase(sortDirection) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Sort sort = Sort.by(direction, validSortBy).and(Sort.by(Sort.Direction.DESC, "id"));

        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        Pageable pageable = PageRequest.of(safePage, safeSize, sort);

        Page<User> workersPage = userRepository.findAll(spec, pageable);

        Map<Long, List<UserDevice>> devicesByUser = userDeviceRepository.findAllNonDeletedUsersDevicesByDealerId(dealer.getId())
                .stream()
                .filter(d -> d.getUser() != null && d.getUser().getId() != null)
                .collect(Collectors.groupingBy(d -> d.getUser().getId()));

        SessionSnapshot snapshot = keycloakSessionService != null
                ? keycloakSessionService.getSnapshot()
                : SessionSnapshot.unverified(LocalDateTime.now(ZoneOffset.UTC));

        Page<UserResponse> mappedPage = workersPage.map(w -> enrichWorkerResponse(
                w,
                devicesByUser.getOrDefault(w.getId(), Collections.emptyList()),
                snapshot
        ));

        LocalDate monthStartDate = today.withDayOfMonth(1);
        List<CutJob> monthJobs = cutJobRepository.findAll(CutJobSpecification.filter(
                dealer.getId(),
                null,
                null,
                null,
                null,
                null,
                monthStartDate.atStartOfDay(),
                today.plusDays(1).atStartOfDay()
        ));
        Map<Long, Long> monthlyJobsByUserId = new HashMap<>();
        for (CutJob job : monthJobs) {
            if (job.getUser() != null && job.getUser().getId() != null) {
                monthlyJobsByUserId.merge(job.getUser().getId(), 1L, Long::sum);
            }
        }

        return new DealerPortalWorkersV2Response(
                summary,
                PageResponse.of(mappedPage),
                monthlyJobsByUserId,
                LocalDateTime.now(ZoneOffset.UTC)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<SystemDeviceResponse> getWorkshopDevices(String status, int page, int size) {
        Dealer dealer = requireAgentDealer();
        return deviceManagementService.getDevices(
                null,
                dealer.getId(),
                Role.USER,
                status,
                null,
                null,
                page,
                size,
                "lastSeenAt",
                "desc"
        );
    }

    @Override
    @Transactional(readOnly = true)
    public DealerPortalLibraryV2Response getLibrary(String search, int page, int size) {
        Dealer dealer = requireAgentDealer();
        long systemTemplateCount = svgFileRepository != null ? svgFileRepository.countByStatus("ACTIVE") : 0L;

        Specification<UserSvgFileV2> allDealerSpec = UserSvgFileV2Specification.filterForAdmin(
                null, null, null, null, null, dealer.getId(), null, null, null, null
        );
        List<UserSvgFileV2> allDealerFiles = userSvgFileV2Repository.findAll(allDealerSpec);
        long dealerTemplateCount = allDealerFiles.size();
        long usedStorageBytes = 0L;
        for (UserSvgFileV2 file : allDealerFiles) {
            if (file.getFileSize() != null) {
                usedStorageBytes += file.getFileSize();
            }
        }

        String cleanSearch = StringUtils.hasText(search) ? search.trim() : null;
        Specification<UserSvgFileV2> filteredSpec = UserSvgFileV2Specification.filterForAdmin(
                cleanSearch, null, null, null, null, dealer.getId(), null, null, null, null
        );
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<UserSvgFileV2> pageResult = userSvgFileV2Repository.findAll(filteredSpec, pageable);

        Page<LibraryItem> mappedItems = pageResult.map(f -> new LibraryItem(
                f.getId(),
                f.getFileName(),
                f.getBrandName(),
                f.getModelName(),
                f.getCategory() != null ? f.getCategory().getName() : f.getProductGroup(),
                f.getFileSize(),
                f.getUser() != null ? f.getUser().getUsername() : null,
                f.getUser() != null ? f.getUser().getFullName() : null,
                f.getCreatedAt(),
                f.getUpdatedAt(),
                f.getStatus()
        ));

        return new DealerPortalLibraryV2Response(
                systemTemplateCount,
                dealerTemplateCount,
                usedStorageBytes,
                PageResponse.of(mappedItems),
                LocalDateTime.now(ZoneOffset.UTC)
        );
    }

    private UserResponse enrichWorkerResponse(User user, List<UserDevice> devices, SessionSnapshot snapshot) {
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

    private DealerPlanV2Response.PackageHistoryItem toHistoryItem(DealerPackageHistory h) {
        return new DealerPlanV2Response.PackageHistoryItem(
                h.getId(),
                h.getAction(),
                h.getChangeDays(),
                h.getNewMaxAccounts(),
                h.getNewTotalDays(),
                h.getNotes(),
                h.getCreatedBy(),
                h.getCreatedAt()
        );
    }

    private Dealer requireAgentDealer() {
        if (!currentUserService.isAgent()) {
            throw new ForbiddenException("Chỉ tài khoản Đại lý (AGENT) mới có quyền truy cập Dealer Portal.", ErrorCodes.FORBIDDEN);
        }
        User currentUser = currentUserService.getCurrentUser();
        if (currentUser.getDealer() != null && !currentUser.getDealer().isDeleted()) {
            return currentUser.getDealer();
        }
        return dealerRepository.findByAgentUserIdAndDeletedFalse(currentUser.getId())
                .orElseThrow(() -> new ForbiddenException(
                        "Tài khoản đại lý này chưa được liên kết với đại lý nào.",
                        ErrorCodes.DEALER_NOT_LINKED
                ));
    }

    private static List<OverviewAlert> buildOverviewAlerts(
            Dealer dealer,
            DealerPackageResponse pkg,
            Long daysRemaining,
            long expiringSoonWorkers,
            long expiredWorkers,
            long error14
    ) {
        List<OverviewAlert> alerts = new ArrayList<>();
        int maxAccounts = pkg.getMaxAccounts() != null ? pkg.getMaxAccounts() : 0;
        int usedAccounts = pkg.getCreatedAccounts() != null ? pkg.getCreatedAccounts() : 0;
        int remainingAccounts = pkg.getRemainingAccounts() != null ? pkg.getRemainingAccounts() : 0;

        if (dealer.isPackageExpired() || !"ACTIVE".equalsIgnoreCase(dealer.getPackageStatus())) {
            alerts.add(new OverviewAlert(
                    "PACKAGE_INACTIVE",
                    "danger",
                    "Gói đại lý đang hết hạn hoặc tạm khóa",
                    "Liên hệ quản trị viên để gia hạn gói trước khi tạo hoặc gia hạn thợ.",
                    "/dealer/plan"
            ));
        } else if (daysRemaining != null && daysRemaining <= 14) {
            alerts.add(new OverviewAlert(
                    "PACKAGE_EXPIRING",
                    "warn",
                    "Gói đại lý sắp hết hạn (còn " + daysRemaining + " ngày)",
                    "Hạn dùng đến " + dealer.getPackageExpiryDate(),
                    "/dealer/plan"
            ));
        }

        if (remainingAccounts > 0) {
            alerts.add(new OverviewAlert(
                    "UNUSED_SEATS",
                    "warn",
                    remainingAccounts + " ghế license chưa dùng",
                    "Đang cấp " + maxAccounts + ", đang dùng " + usedAccounts,
                    "/users"
            ));
        }

        if (expiredWorkers > 0 || expiringSoonWorkers > 0) {
            String title = expiredWorkers > 0
                    ? expiredWorkers + " tài khoản thợ đã hết hạn"
                    : expiringSoonWorkers + " tài khoản thợ sắp hết hạn trong 7 ngày";
            String meta = expiringSoonWorkers > 0 && expiredWorkers > 0
                    ? expiringSoonWorkers + " tài khoản sắp hết hạn · kiểm tra và gia hạn từ quỹ ngày"
                    : "Kiểm tra thời hạn sử dụng trong mục Thợ của xưởng";
            alerts.add(new OverviewAlert(
                    "WORKER_EXPIRY",
                    expiredWorkers > 0 ? "danger" : "warn",
                    title,
                    meta,
                    "/users"
            ));
        }

        if (error14 > 0) {
            alerts.add(new OverviewAlert(
                    "CUT_ERRORS",
                    "info",
                    error14 + " lệnh cắt lại / lệch dao trong 14 ngày",
                    "Xem chi tiết từng ca cắt trong Lịch sử cắt",
                    "/dealer/cut-history"
            ));
        }

        return alerts;
    }

    private static Long computeDaysRemaining(LocalDate expiryDate, LocalDate today) {
        if (expiryDate == null) {
            return null;
        }
        return ChronoUnit.DAYS.between(today, expiryDate);
    }

    private static boolean isErrorOutcome(CutOutcome outcome) {
        return outcome == CutOutcome.RECUT || outcome == CutOutcome.MISALIGNED;
    }

    private static String resolveJobUsername(CutJob job) {
        if (StringUtils.hasText(job.getUsername())) {
            return job.getUsername().trim();
        }
        if (job.getUser() != null && StringUtils.hasText(job.getUser().getUsername())) {
            return job.getUser().getUsername().trim();
        }
        return "unknown";
    }

    private static String normalizePeriod(String period) {
        if (!StringUtils.hasText(period)) {
            return "MONTH";
        }
        String p = period.trim().toUpperCase(Locale.ROOT);
        if ("WEEK".equals(p) || "MONTH".equals(p) || "QUARTER".equals(p)) {
            return p;
        }
        return "MONTH";
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static class DailyBucket {
        long total = 0;
        long completed = 0;
        long error = 0;
    }

    private static class VehicleAccumulator {
        final String label;
        long count = 0;

        VehicleAccumulator(String label) {
            this.label = label;
        }
    }

    private static class WorkerAccumulator {
        final Long userId;
        final String username;
        final String fullName;
        long total = 0;
        long error = 0;
        BigDecimal filmMeters = BigDecimal.ZERO;
        boolean hasFilmMeters = false;
        LocalDateTime lastCutAt;

        WorkerAccumulator(Long userId, String username, String fullName) {
            this.userId = userId;
            this.username = username;
            this.fullName = fullName;
        }
    }
}
