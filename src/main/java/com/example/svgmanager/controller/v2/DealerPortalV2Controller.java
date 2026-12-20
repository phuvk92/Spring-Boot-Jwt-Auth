package com.example.svgmanager.controller.v2;

import com.example.svgmanager.dto.response.DealerPlanV2Response;
import com.example.svgmanager.dto.response.DealerPortalOverviewV2Response;
import com.example.svgmanager.dto.response.DealerPortalReportV2Response;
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
@Tag(name = "Dealer Portal V2", description = "API V2 phục vụ Tổng quan, Báo cáo và Gói cước của Dealer Portal (AGENT tenant-isolated)")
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
}
