package com.example.svgmanager.dto.response;

import com.example.svgmanager.entity.DealerLogoEvent;
import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Lịch sử thao tác Logo đại lý (DEALER_LOGO_CREATED / UPDATED / DELETED)")
public record DealerLogoEventResponse(
        Long id,
        Long dealerId,
        String dealerCode,
        String dealerName,
        Long actorUserId,
        String actorUsername,
        String actorRole,
        String action,
        Long logoVersion,
        String result,
        String originalFilename,
        String contentType,
        Long fileSize,
        String details,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime createdAt
) {
    public static DealerLogoEventResponse from(DealerLogoEvent e) {
        return new DealerLogoEventResponse(
                e.getId(),
                e.getDealerId(),
                e.getDealerCode(),
                e.getDealerName(),
                e.getActorUserId(),
                e.getActorUsername(),
                e.getActorRole(),
                e.getAction(),
                e.getLogoVersion(),
                e.getResult(),
                e.getOriginalFilename(),
                e.getContentType(),
                e.getFileSize(),
                e.getDetails(),
                e.getCreatedAt()
        );
    }
}
