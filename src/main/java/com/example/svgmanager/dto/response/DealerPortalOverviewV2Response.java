package com.example.svgmanager.dto.response;

import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Dữ liệu tổng quan Dealer Portal (API V2, cách ly theo đại lý đang đăng nhập)")
public record DealerPortalOverviewV2Response(
        DealerInfo dealer,
        LicenseInfo license,
        KpiSummary kpis,
        List<DailyOutputPoint> dailyOutput,
        int maxDailyJobs,
        String chartRangeLabel,
        List<OverviewAlert> alerts,
        String workerStatsPeriodLabel,
        List<WorkerOutputStat> workerStats,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime generatedAt
) {

    public record DealerInfo(
            Long id,
            String code,
            String name,
            String plan,
            String status,
            String packageStatus,
            @JsonFormat(pattern = "yyyy-MM-dd")
            LocalDate packageExpiryDate,
            Long daysRemaining,
            boolean packageExpired,
            boolean hasLogo,
            Long logoVersion
    ) {
    }

    public record LicenseInfo(
            int usedAccounts,
            int maxAccounts,
            int remainingAccounts,
            int totalAllocatedDays,
            int usedAllocatedDays,
            int remainingAllocatedDays,
            long activatedDevices,
            int maxTotalDevices
    ) {
    }

    public record KpiSummary(
            long yesterdayJobs,
            long todayJobs,
            long totalJobs14Days,
            long errorJobs14Days,
            Double errorRatePercent,
            long activeWorkers,
            long totalWorkers,
            long onlineWorkers,
            boolean presenceVerified,
            BigDecimal monthFilmMeters,
            BigDecimal avgFilmMetersPerJob
    ) {
    }

    public record DailyOutputPoint(
            String date,
            String dayLabel,
            long totalJobs,
            long completedJobs,
            long errorJobs
    ) {
    }

    public record OverviewAlert(
            String key,
            String severity,
            String title,
            String meta,
            String actionRoute
    ) {
    }

    public record WorkerOutputStat(
            Long userId,
            String username,
            String fullName,
            long totalJobs,
            long errorJobs,
            Double errorRatePercent,
            @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
            LocalDateTime lastCutAt,
            BigDecimal totalFilmMeters
    ) {
    }
}
