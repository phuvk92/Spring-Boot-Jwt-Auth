package com.example.svgmanager.dto.internal.v2;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Thông tin đại lý và branding trả về cho Cutting App Client")
public record InternalDealerBrandingSummary(
        Long id,
        String code,
        String name,
        InternalDealerBrandingDetail branding
) {
}
