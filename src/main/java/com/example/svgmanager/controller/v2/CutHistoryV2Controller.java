package com.example.svgmanager.controller.v2;

import com.example.svgmanager.dto.response.CutHistoryStatsV2Response;
import com.example.svgmanager.dto.response.CutJobV2Response;
import com.example.svgmanager.dto.response.PageResponse;
import com.example.svgmanager.service.CutHistoryV2Service;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/v2/cut-history")
@PreAuthorize("hasAnyRole('ADMIN', 'AGENT')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Cut History V2", description = "API V2 Lịch sử cắt cho Admin (toàn hệ thống) và Đại lý (cách ly theo tenant)")
public class CutHistoryV2Controller {

    private final CutHistoryV2Service cutHistoryV2Service;

    public CutHistoryV2Controller(CutHistoryV2Service cutHistoryV2Service) {
        this.cutHistoryV2Service = cutHistoryV2Service;
    }

    @GetMapping
    @Operation(summary = "Danh sách lịch sử cắt phân trang và lọc (ADMIN toàn hệ thống, AGENT chỉ đại lý mình)")
    public ResponseEntity<PageResponse<CutJobV2Response>> getCutHistory(
            @RequestParam(required = false) @Parameter(description = "ID đại lý (chỉ dành cho ADMIN; AGENT sẽ bị từ chối nếu khác đại lý mình)") Long dealerId,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) @Parameter(description = "COMPLETED | RECUT | MISALIGNED | ERRORS") String outcome,
            @RequestParam(required = false) String status,
            @RequestParam(required = false, name = "q") String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "cutAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDirection
    ) {
        return ResponseEntity.ok(cutHistoryV2Service.getCutHistory(
                dealerId, userId, username, outcome, status, keyword, from, to, page, size, sortBy, sortDirection
        ));
    }

    @GetMapping("/stats")
    @Operation(summary = "Thống kê tổng hợp lịch sử cắt theo phạm vi và bộ lọc hiện hành")
    public ResponseEntity<CutHistoryStatsV2Response> getCutHistoryStats(
            @RequestParam(required = false) Long dealerId,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String outcome,
            @RequestParam(required = false) String status,
            @RequestParam(required = false, name = "q") String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to
    ) {
        return ResponseEntity.ok(cutHistoryV2Service.getCutHistoryStats(
                dealerId, userId, username, outcome, status, keyword, from, to
        ));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết một lệnh cắt (kiểm tra quyền đại lý đối với AGENT)")
    public ResponseEntity<CutJobV2Response> getCutJobDetail(@PathVariable Long id) {
        return ResponseEntity.ok(cutHistoryV2Service.getCutJobDetail(id));
    }

    @GetMapping("/export")
    @Operation(summary = "Xuất Excel/CSV lịch sử cắt theo phạm vi và bộ lọc hiện hành")
    public ResponseEntity<byte[]> exportCutHistory(
            @RequestParam(required = false) Long dealerId,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String outcome,
            @RequestParam(required = false) String status,
            @RequestParam(required = false, name = "q") String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to
    ) {
        byte[] csv = cutHistoryV2Service.exportCutHistoryCsv(
                dealerId, userId, username, outcome, status, keyword, from, to
        );
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"pcut-lich-su-cat.csv\"")
                .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
                .body(csv);
    }
}
