package com.example.svgmanager.controller.v2;

import com.example.svgmanager.dto.response.DealerPlanV2Response;
import com.example.svgmanager.dto.response.DealerPortalLibraryV2Response;
import com.example.svgmanager.dto.response.DealerPortalOverviewV2Response;
import com.example.svgmanager.dto.response.DealerPortalReportV2Response;
import com.example.svgmanager.dto.response.DealerPortalWorkersV2Response;
import com.example.svgmanager.dto.response.PageResponse;
import com.example.svgmanager.dto.response.SystemDeviceResponse;
import com.example.svgmanager.service.DealerPortalV2Service;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2/dealer-portal")
@PreAuthorize("hasRole('AGENT')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Dealer Portal V2", description = "API V2 phục vụ Tổng quan, Báo cáo, Thợ của xưởng và Gói cước của Dealer Portal (AGENT tenant-isolated)")
public class DealerPortalV2Controller {

    private final DealerPortalV2Service dealerPortalV2Service;

    public DealerPortalV2Controller(DealerPortalV2Service dealerPortalV2Service) {
        this.dealerPortalV2Service = dealerPortalV2Service;
    }

    @GetMapping("/overview")
    @Operation(summary = "Lấy số liệu tổng quan xưởng (KPI, sản lượng 14 ngày, cảnh báo, top thợ)")
    public ResponseEntity<DealerPortalOverviewV2Response> getOverview() {
        return ResponseEntity.ok(dealerPortalV2Service.getOverview());
    }

    @GetMapping("/reports")
    @Operation(summary = "Lấy báo cáo sản lượng theo kỳ (WEEK, MONTH, QUARTER)")
    public ResponseEntity<DealerPortalReportV2Response> getReport(
            @RequestParam(defaultValue = "MONTH") @Parameter(description = "WEEK | MONTH | QUARTER") String period
    ) {
        return ResponseEntity.ok(dealerPortalV2Service.getReport(period));
    }

    @GetMapping("/plan")
    @Operation(summary = "Lấy thông tin gói cước, thiết bị, quỹ ngày và quỹ lượt cắt của đại lý")
    public ResponseEntity<DealerPlanV2Response> getPlan() {
        return ResponseEntity.ok(dealerPortalV2Service.getPlan());
    }

    @GetMapping("/workers")
    @Operation(
            summary = "Danh sách Thợ của xưởng và thống kê tổng hợp (chỉ role USER thuộc đại lý đang đăng nhập)",
            description = "Lọc bắt buộc theo đại lý của AGENT đang đăng nhập và role = USER ngay tại Backend trước khi tìm kiếm, lọc trạng thái, sắp xếp và phân trang."
    )
    public ResponseEntity<DealerPortalWorkersV2Response> getWorkers(
            @RequestParam(required = false) @Parameter(description = "Tìm kiếm theo tên đăng nhập, họ tên, email hoặc số điện thoại") String search,
            @RequestParam(required = false, defaultValue = "ALL") @Parameter(description = "ALL | ACTIVE | EXPIRING_SOON | EXPIRED | LOCKED") String status,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false) String expirationStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDirection
    ) {
        return ResponseEntity.ok(dealerPortalV2Service.getWorkers(
                search, status, enabled, expirationStatus, page, size, sortBy, sortDirection));
    }

    @GetMapping("/devices")
    @Operation(
            summary = "Danh sách thiết bị của thợ trong xưởng (chỉ role USER thuộc đại lý đang đăng nhập)",
            description = "Phục vụ drawer Thu hồi phiên & Thiết bị trong xưởng, không bao gồm tài khoản AGENT hay ADMIN."
    )
    public ResponseEntity<PageResponse<SystemDeviceResponse>> getWorkshopDevices(
            @RequestParam(defaultValue = "ACTIVE") @Parameter(description = "ACTIVE | REVOKED | ALL") String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size
    ) {
        return ResponseEntity.ok(dealerPortalV2Service.getWorkshopDevices(status, page, size));
    }

    @GetMapping("/library")
    @Operation(
            summary = "Kho mẫu riêng của đại lý và số lượng mẫu dùng chung hệ thống (API V2)",
            description = "Trả về thống kê mẫu dùng chung, mẫu riêng V2 của đại lý và danh sách phân trang mẫu riêng."
    )
    public ResponseEntity<DealerPortalLibraryV2Response> getLibrary(
            @RequestParam(required = false) @Parameter(description = "Tìm kiếm theo tên file, hãng xe, mẫu xe") String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(dealerPortalV2Service.getLibrary(search, page, size));
    }
}
