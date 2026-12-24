package com.example.svgmanager.dto.response;

import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.Map;

@Schema(description = "Danh sách Thợ của xưởng và thống kê tổng hợp (API V2, chỉ role USER thuộc đại lý đang đăng nhập)")
public record DealerPortalWorkersV2Response(
        WorkerSummary summary,
        PageResponse<UserResponse> workers,
        Map<Long, Long> monthlyJobsByUserId,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime checkedAt
) {

    @Schema(description = "Thống kê tổng hợp tài khoản thợ (chỉ tính role USER thuộc đại lý)")
    public record WorkerSummary(
            long totalWorkers,
            long activeWorkers,
            long expiredWorkers,
            long expiringSoonWorkers,
            long lockedWorkers,
            int usedSeats,
            int maxSeats,
            int remainingSeats
    ) {
    }
}
