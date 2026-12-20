package com.example.svgmanager.dto.response;

import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Chi tiết gói cước, thiết bị, quỹ ngày và quỹ lượt cắt của đại lý (API V2)")
public record DealerPlanV2Response(
        Long dealerId,
        String dealerCode,
        String dealerName,
        String plan,
        String dueDate,
        String dealerStatus,
        DealerPackageResponse accountPackage,
        long activatedDevices,
        int maxTotalDevices,
        Long daysRemaining,
        DealerCutQuotaResponse cutQuota,
        List<PackageHistoryItem> recentHistory
) {

    public record PackageHistoryItem(
            Long id,
            String action,
            Integer changeDays,
            Integer newMaxAccounts,
            Integer newTotalDays,
            String notes,
            String createdBy,
            @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
            LocalDateTime createdAt
    ) {
    }
}
