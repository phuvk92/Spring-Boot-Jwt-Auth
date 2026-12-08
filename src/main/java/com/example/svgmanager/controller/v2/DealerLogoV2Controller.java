package com.example.svgmanager.controller.v2;

import com.example.svgmanager.dto.response.DealerLogoEventResponse;
import com.example.svgmanager.dto.response.DealerLogoResponse;
import com.example.svgmanager.dto.response.ErrorResponse;
import com.example.svgmanager.dto.response.PageResponse;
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
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v2/dealers")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Dealer Logo V2", description = "API V2 quản lý Logo thương hiệu đại lý (Admin & Dealer Portal)")
public class DealerLogoV2Controller {

    private final DealerLogoService dealerLogoService;

    public DealerLogoV2Controller(DealerLogoService dealerLogoService) {
        this.dealerLogoService = dealerLogoService;
    }

    // -----------------------------------------------------------------------
    // Dealer Self-Service Endpoints (/api/v2/dealers/me/logo)
    // -----------------------------------------------------------------------

    @GetMapping("/me/logo")
    @PreAuthorize("hasRole('AGENT')")
    @Operation(summary = "Dealer xem metadata Logo hiện tại của đại lý mình")
    public ResponseEntity<DealerLogoResponse> getMyLogo() {
        return ResponseEntity.ok(dealerLogoService.getMyDealerLogo());
    }

    @PostMapping(value = "/me/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('AGENT')")
    @Operation(summary = "Dealer tải lên hoặc thay thế Logo của đại lý mình")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Upload thành công", content = @Content(schema = @Schema(implementation = DealerLogoResponse.class))),
            @ApiResponse(responseCode = "400", description = "File không hợp lệ / định dạng không hỗ trợ", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "413", description = "Vượt quá dung lượng tối đa", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<DealerLogoResponse> uploadMyLogo(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(dealerLogoService.uploadMyDealerLogo(file));
    }

    @PutMapping(value = "/me/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('AGENT')")
    @Operation(summary = "Dealer cập nhật / thay đổi Logo của đại lý mình")
    public ResponseEntity<DealerLogoResponse> updateMyLogo(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(dealerLogoService.uploadMyDealerLogo(file));
    }

    @DeleteMapping("/me/logo")
    @PreAuthorize("hasRole('AGENT')")
    @Operation(summary = "Dealer xóa Logo hiện tại (quay về mặc định PCUT)")
    public ResponseEntity<DealerLogoResponse> deleteMyLogo() {
        return ResponseEntity.ok(dealerLogoService.deleteMyDealerLogo());
    }

    @GetMapping("/me/logo/file")
    @PreAuthorize("hasRole('AGENT')")
    @Operation(summary = "Dealer xem hoặc tải xuống file ảnh Logo của đại lý mình")
    public ResponseEntity<byte[]> getMyLogoFile(
            @RequestParam(defaultValue = "false") boolean download,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch
    ) {
        DealerLogoBinary binary = dealerLogoService.loadMyDealerLogoFile();
        return buildBinaryLogoResponse(binary, download, ifNoneMatch);
    }

    @GetMapping("/me/logo/history")
    @PreAuthorize("hasRole('AGENT')")
    @Operation(summary = "Dealer xem lịch sử thao tác Logo của đại lý mình")
    public ResponseEntity<PageResponse<DealerLogoEventResponse>> getMyLogoHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(dealerLogoService.getMyDealerLogoHistory(page, size));
    }

    // -----------------------------------------------------------------------
    // Admin Management Endpoints (/api/v2/dealers/{dealerId}/logo)
    // -----------------------------------------------------------------------

    @GetMapping("/{dealerId}/logo")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Admin xem metadata Logo của một đại lý")
    public ResponseEntity<DealerLogoResponse> getDealerLogo(@PathVariable Long dealerId) {
        return ResponseEntity.ok(dealerLogoService.getDealerLogo(dealerId));
    }

    @PostMapping(value = "/{dealerId}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Admin tải lên hoặc thay thế Logo cho một đại lý")
    public ResponseEntity<DealerLogoResponse> uploadDealerLogo(
            @PathVariable Long dealerId,
            @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.ok(dealerLogoService.uploadDealerLogo(dealerId, file));
    }

    @PutMapping(value = "/{dealerId}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Admin cập nhật Logo cho một đại lý")
    public ResponseEntity<DealerLogoResponse> updateDealerLogo(
            @PathVariable Long dealerId,
            @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.ok(dealerLogoService.uploadDealerLogo(dealerId, file));
    }

    @DeleteMapping("/{dealerId}/logo")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Admin xóa Logo của một đại lý")
    public ResponseEntity<DealerLogoResponse> deleteDealerLogo(@PathVariable Long dealerId) {
        return ResponseEntity.ok(dealerLogoService.deleteDealerLogo(dealerId));
    }

    @GetMapping("/{dealerId}/logo/file")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Admin xem hoặc tải xuống file ảnh Logo của một đại lý")
    public ResponseEntity<byte[]> getDealerLogoFile(
            @PathVariable Long dealerId,
            @RequestParam(defaultValue = "false") boolean download,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch
    ) {
        DealerLogoBinary binary = dealerLogoService.loadDealerLogoFile(dealerId);
        return buildBinaryLogoResponse(binary, download, ifNoneMatch);
    }

    @GetMapping("/{dealerId}/logo/history")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Admin xem lịch sử thao tác Logo của một đại lý")
    public ResponseEntity<PageResponse<DealerLogoEventResponse>> getDealerLogoHistory(
            @PathVariable Long dealerId,
            @RequestParam(required = false) String action,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(dealerLogoService.getDealerLogoHistory(dealerId, action, page, size));
    }

    @GetMapping("/logo-history")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGENT')")
    @Operation(summary = "Lịch sử thao tác Logo (ADMIN xem toàn hệ thống hoặc theo dealerId, AGENT chỉ xem đại lý mình)")
    public ResponseEntity<PageResponse<DealerLogoEventResponse>> getLogoHistory(
            @RequestParam(required = false) Long dealerId,
            @RequestParam(required = false) String action,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(dealerLogoService.getDealerLogoHistory(dealerId, action, page, size));
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    public static ResponseEntity<byte[]> buildBinaryLogoResponse(DealerLogoBinary binary, boolean download, String ifNoneMatch) {
        if (matchesIfNoneMatch(ifNoneMatch, binary.etag())) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                    .header(HttpHeaders.ETAG, binary.etag())
                    .header(HttpHeaders.VARY, HttpHeaders.AUTHORIZATION)
                    .cacheControl(CacheControl.noCache().cachePrivate().mustRevalidate())
                    .build();
        }

        ContentDisposition disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(binary.filename(), StandardCharsets.UTF_8)
                .build();

        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .header(HttpHeaders.ETAG, binary.etag())
                .header(HttpHeaders.VARY, HttpHeaders.AUTHORIZATION)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noCache().cachePrivate().mustRevalidate())
                .contentType(MediaType.parseMediaType(binary.contentType()))
                .contentLength(binary.bytes().length);

        if ("image/svg+xml".equalsIgnoreCase(binary.contentType())) {
            builder.header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; sandbox");
        }

        return builder.body(binary.bytes());
    }

    public static boolean matchesIfNoneMatch(String ifNoneMatch, String currentEtag) {
        if (!StringUtils.hasText(ifNoneMatch) || !StringUtils.hasText(currentEtag)) {
            return false;
        }
        String trimmed = ifNoneMatch.trim();
        if ("*".equals(trimmed)) {
            return true;
        }
        String normalizedCurrent = normalizeEtag(currentEtag);
        for (String candidate : trimmed.split(",")) {
            if (normalizedCurrent.equals(normalizeEtag(candidate))) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeEtag(String etag) {
        String t = etag.trim();
        if (t.startsWith("W/") || t.startsWith("w/")) {
            t = t.substring(2).trim();
        }
        return t;
    }
}
