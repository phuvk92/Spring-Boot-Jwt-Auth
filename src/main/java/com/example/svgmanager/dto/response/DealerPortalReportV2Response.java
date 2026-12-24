package com.example.svgmanager.dto.response;

import com.example.svgmanager.dto.response.DealerPortalOverviewV2Response.WorkerOutputStat;
import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Báo cáo sản lượng cắt theo kỳ (Tuần / Tháng / Quý) trong phạm vi đại lý")
public record DealerPortalReportV2Response(
        String period,
        String periodLabel,
        @JsonFormat(pattern = "yyyy-MM-dd")
        LocalDate fromDate,
        @JsonFormat(pattern = "yyyy-MM-dd")
        LocalDate toDate,
        long totalJobs,
        long completedJobs,
        long recutJobs,
        long misalignedJobs,
        long errorJobs,
        Double errorRatePercent,
        long uniqueVehicles,
        long uniqueWorkers,
        long totalCutsConsumed,
        BigDecimal totalFilmMeters,
        BigDecimal wastedFilmMeters,
        List<TopVehicleStat> topModels,
        List<ErrorCauseStat> errorCauses,
        List<WorkerOutputStat> workerBreakdown,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime generatedAt
) {

    public record TopVehicleStat(
            String vehicleLabel,
            long jobCount,
            int sharePercent
    ) {
    }

    public record ErrorCauseStat(
            String code,
            String label,
            long count,
            int sharePercent,
            String color
    ) {
    }
}
