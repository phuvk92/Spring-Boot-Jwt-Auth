package com.example.svgmanager.dto.response;

import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Kho mẫu riêng của đại lý và thống kê dùng chung (API V2, tenant-isolated)")
public record DealerPortalLibraryV2Response(
        long systemTemplateCount,
        long dealerTemplateCount,
        long usedStorageBytes,
        PageResponse<LibraryItem> items,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime generatedAt
) {

    @Schema(description = "Thông tin một mẫu SVG thuộc đại lý")
    public record LibraryItem(
            Long id,
            String fileName,
            String brandName,
            String modelName,
            String categoryName,
            Long fileSize,
            String uploadedByUsername,
            String uploadedByFullName,
            @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
            LocalDateTime createdAt,
            @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
            LocalDateTime updatedAt,
            String status
    ) {
    }
}
