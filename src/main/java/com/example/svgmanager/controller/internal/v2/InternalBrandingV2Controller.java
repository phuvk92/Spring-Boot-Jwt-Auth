package com.example.svgmanager.controller.internal.v2;

import com.example.svgmanager.controller.v2.DealerLogoV2Controller;
import com.example.svgmanager.dto.internal.v2.InternalBrandingV2Response;
import com.example.svgmanager.dto.response.ErrorResponse;
import com.example.svgmanager.service.DealerLogoService;
import com.example.svgmanager.service.DealerLogoService.DealerLogoBinary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/internal/v2/branding")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Internal Branding V2", description = "Internal API V2 cho App cắt lấy branding & logo đại lý hiện tại")
public class InternalBrandingV2Controller {

    private final DealerLogoService dealerLogoService;

    public InternalBrandingV2Controller(DealerLogoService dealerLogoService) {
        this.dealerLogoService = dealerLogoService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'AGENT', 'USER')")
    @Operation(
            summary = "Lấy thông tin branding & logo hiện tại của đại lý thuộc User đang đăng nhập",
            description = "Resolve trực tiếp user -> dealer từ Database theo JWT Bearer token (không nhận dealerId từ client). "
                    + "Hỗ trợ If-None-Match / ETag để App cắt cache và đồng bộ realtime khi đại lý thay đổi hoặc xóa logo."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Thông tin branding hiện tại",
                    content = @Content(schema = @Schema(implementation = InternalBrandingV2Response.class))),
            @ApiResponse(responseCode = "304", description = "Branding chưa thay đổi theo ETag"),
            @ApiResponse(responseCode = "401", description = "Chưa xác thực hoặc phiên đã bị thu hồi",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<InternalBrandingV2Response> getBranding(
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch
    ) {
        InternalBrandingV2Response branding = dealerLogoService.getInternalBrandingForCurrentUser();
        if (DealerLogoV2Controller.matchesIfNoneMatch(ifNoneMatch, branding.etag())) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                    .header(HttpHeaders.ETAG, branding.etag())
                    .header(HttpHeaders.VARY, HttpHeaders.AUTHORIZATION)
                    .cacheControl(CacheControl.noCache().cachePrivate().mustRevalidate())
                    .build();
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.ETAG, branding.etag())
                .header(HttpHeaders.VARY, HttpHeaders.AUTHORIZATION)
                .cacheControl(CacheControl.noCache().cachePrivate().mustRevalidate())
                .body(branding);
    }

    @GetMapping("/logo")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGENT', 'USER')")
    @Operation(
            summary = "Tải binary ảnh Logo của đại lý thuộc User đang đăng nhập",
            description = "Trả file ảnh thực tế (PNG/JPEG/WEBP/SVG đã sanitize) kèm ETag và Cache-Control. "
                    + "Trả 404 DEALER_LOGO_NOT_FOUND nếu user không thuộc đại lý hoặc đại lý chưa cấu hình logo."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Nội dung file logo"),
            @ApiResponse(responseCode = "304", description = "File logo chưa thay đổi theo ETag"),
            @ApiResponse(responseCode = "404", description = "Đại lý chưa cấu hình logo",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<byte[]> getBrandingLogo(
            @RequestParam(defaultValue = "false") boolean download,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch
    ) {
        DealerLogoBinary binary = dealerLogoService.loadInternalBrandingLogoForCurrentUser();
        return DealerLogoV2Controller.buildBinaryLogoResponse(binary, download, ifNoneMatch);
    }
}
