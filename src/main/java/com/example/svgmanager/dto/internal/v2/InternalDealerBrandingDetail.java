package com.example.svgmanager.dto.internal.v2;

import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Chi tiết logo & branding cho Cutting App Client")
public record InternalDealerBrandingDetail(
        @Schema(description = "Đại lý có cấu hình logo riêng hay không")
        boolean hasLogo,

        @Schema(description = "Đường dẫn API tải logo binary (/api/internal/v2/branding/logo?v=...)", nullable = true)
        String logoUrl,

        @Schema(description = "Phiên bản logo (dùng để invalidate cache trên app cắt)")
        Long logoVersion,

        @Schema(description = "Thời điểm cập nhật logo gần nhất (UTC)", nullable = true)
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime logoUpdatedAt,

        @Schema(description = "ETag của logo hoặc branding mặc định")
        String etag,

        @Schema(description = "MIME type của file logo", nullable = true)
        String contentType,

        @Schema(description = "Kích thước file logo (bytes)", nullable = true)
        Long fileSize,

        @Schema(description = "Chiều rộng ảnh (px)", nullable = true)
        Integer width,

        @Schema(description = "Chiều cao ảnh (px)", nullable = true)
        Integer height,

        @Schema(description = "True nếu dùng logo mặc định của PCUT")
        boolean defaultLogo
) {
}
