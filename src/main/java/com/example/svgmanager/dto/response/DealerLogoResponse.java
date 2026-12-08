package com.example.svgmanager.dto.response;

import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Thông tin metadata Logo thương hiệu của đại lý (API V2)")
public record DealerLogoResponse(
        @Schema(description = "ID đại lý", example = "4")
        Long dealerId,

        @Schema(description = "Mã đại lý", example = "DL-0133")
        String dealerCode,

        @Schema(description = "Tên đại lý", example = "Film Đà Nẵng Auto")
        String dealerName,

        @Schema(description = "Đại lý hiện có logo hay chưa", example = "true")
        boolean hasLogo,

        @Schema(description = "URL API V2 hiển thị ảnh logo (null nếu chưa có logo)", nullable = true)
        String logoUrl,

        @Schema(description = "URL API V2 tải xuống logo (null nếu chưa có logo)", nullable = true)
        String downloadUrl,

        @Schema(description = "Tên file gốc khi upload", nullable = true)
        String originalFilename,

        @Schema(description = "MIME content type của logo", nullable = true)
        String contentType,

        @Schema(description = "Kích thước file (bytes)", nullable = true)
        Long fileSize,

        @Schema(description = "Chiều rộng ảnh (px)", nullable = true)
        Integer width,

        @Schema(description = "Chiều cao ảnh (px)", nullable = true)
        Integer height,

        @Schema(description = "Phiên bản logo (tăng dần khi tạo/cập nhật/xóa)", example = "3")
        Long logoVersion,

        @Schema(description = "ETag dùng cho cache / If-None-Match", nullable = true)
        String etag,

        @Schema(description = "Thời điểm cập nhật gần nhất (UTC)", nullable = true)
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime logoUpdatedAt,

        @Schema(description = "Username người cập nhật gần nhất", nullable = true)
        String logoUpdatedBy,

        @Schema(description = "Dung lượng tối đa cho phép (bytes)", example = "2097152")
        Long maxFileSizeBytes
) {
}
