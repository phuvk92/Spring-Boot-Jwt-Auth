package com.example.svgmanager.dto.response;

import com.example.svgmanager.util.UtcLocalDateTimeSerializer;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Cấu hình nhận diện riêng (Dealer Branding V2) của đại lý hiện tại")
public record DealerBrandingV2Response(
        Long dealerId,
        String dealerCode,
        String dealerName,
        boolean customized,
        String displayName,
        String slogan,
        String hotline,
        String primaryColor,
        String secondaryColor,
        String theme,
        boolean allowWorkerThemeToggle,
        boolean showDealerNameNextToLogo,
        boolean protectScreenCapture,
        String receiptFooter,
        boolean printLogoOnReceipt,
        boolean watermarkPdf,
        boolean hasLogo,
        Long logoVersion,
        String logoFilename,
        boolean hasLoginBg,
        String loginBgFilename,
        boolean hasWatermark,
        String watermarkFilename,
        boolean hasAppIcon,
        String appIconFilename,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class)
        LocalDateTime updatedAt
) {
}
