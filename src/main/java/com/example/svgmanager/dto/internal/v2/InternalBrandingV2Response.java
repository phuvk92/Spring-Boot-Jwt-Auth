package com.example.svgmanager.dto.internal.v2;

import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Response cho GET /api/internal/v2/branding (App cắt lấy branding/logo đại lý hiện tại)")
public record InternalBrandingV2Response(
        @Schema(description = "Thông tin đại lý trực thuộc hiện tại (null nếu user độc lập)", nullable = true)
        InternalDealerBrandingSummary dealer,

        @Schema(description = "Có logo đại lý hay không (false => dùng logo mặc định PCUT)")
        boolean hasLogo,

        @Schema(description = "URL tải binary logo (/api/internal/v2/branding/logo?v=...)", nullable = true)
        String logoUrl,

        @Schema(description = "Phiên bản logo hiện tại", example = "1")
        Long logoVersion,

        @Schema(description = "Thời điểm cập nhật logo gần nhất (UTC)", nullable = true)
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime logoUpdatedAt,

        @Schema(description = "Thương hiệu mặc định hệ thống", example = "PCUT")
        String defaultBrandName,

        @Schema(description = "ETag để client cache / kiểm tra If-None-Match")
        String etag
) {
}
