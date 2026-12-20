package com.example.svgmanager.controller.v2;

import com.example.svgmanager.dto.request.UpdateDealerBrandingRequest;
import com.example.svgmanager.dto.response.DealerBrandingV2Response;
import com.example.svgmanager.service.DealerBrandingV2Service;
import com.example.svgmanager.service.DealerBrandingV2Service.BrandingAssetBinary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v2/dealers/me/branding")
@PreAuthorize("hasRole('AGENT')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Dealer Branding V2", description = "API V2 cấu hình nhận diện riêng của đại lý (AGENT)")
public class DealerBrandingV2Controller {

    private final DealerBrandingV2Service dealerBrandingV2Service;

    public DealerBrandingV2Controller(DealerBrandingV2Service dealerBrandingV2Service) {
        this.dealerBrandingV2Service = dealerBrandingV2Service;
    }

    @GetMapping
    @Operation(summary = "Lấy cấu hình nhận diện riêng của đại lý hiện tại")
    public ResponseEntity<DealerBrandingV2Response> getMyBranding() {
        return ResponseEntity.ok(dealerBrandingV2Service.getMyBranding());
    }

    @PutMapping
    @Operation(summary = "Lưu cập nhật cấu hình nhận diện riêng của đại lý hiện tại")
    public ResponseEntity<DealerBrandingV2Response> updateMyBranding(
            @Valid @RequestBody UpdateDealerBrandingRequest request
    ) {
        return ResponseEntity.ok(dealerBrandingV2Service.updateMyBranding(request));
    }

    @DeleteMapping
    @Operation(summary = "Khôi phục nhận diện mặc định PCUT")
    public ResponseEntity<DealerBrandingV2Response> resetMyBranding() {
        return ResponseEntity.ok(dealerBrandingV2Service.resetMyBranding());
    }

    @PostMapping(value = "/assets/{slot}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Tải lên hình ảnh tuỳ chỉnh (login-bg, watermark, app-icon)")
    public ResponseEntity<DealerBrandingV2Response> uploadAsset(
            @PathVariable String slot,
            @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.ok(dealerBrandingV2Service.uploadMyAsset(slot, file));
    }

    @GetMapping("/assets/{slot}")
    @Operation(summary = "Xem hình ảnh tuỳ chỉnh (login-bg, watermark, app-icon)")
    public ResponseEntity<byte[]> getAsset(@PathVariable String slot) {
        BrandingAssetBinary binary = dealerBrandingV2Service.loadMyAsset(slot);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(binary.contentType()))
                .cacheControl(CacheControl.noCache().cachePrivate().mustRevalidate())
                .body(binary.bytes());
    }

    @DeleteMapping("/assets/{slot}")
    @Operation(summary = "Xoá hình ảnh tuỳ chỉnh (login-bg, watermark, app-icon)")
    public ResponseEntity<DealerBrandingV2Response> deleteAsset(@PathVariable String slot) {
        return ResponseEntity.ok(dealerBrandingV2Service.deleteMyAsset(slot));
    }
}
