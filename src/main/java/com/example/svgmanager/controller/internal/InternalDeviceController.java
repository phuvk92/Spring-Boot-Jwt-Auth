package com.example.svgmanager.controller.internal;

import com.example.svgmanager.dto.request.HeartbeatRequest;
import com.example.svgmanager.dto.response.HeartbeatResponse;
import com.example.svgmanager.dto.response.UserDeviceResponse;
import com.example.svgmanager.security.CurrentUserService;
import com.example.svgmanager.service.SessionMonitoringService;
import com.example.svgmanager.service.UserDeviceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/internal/devices")
@Tag(name = "Internal Devices", description = "Máy đã đăng ký và heartbeat trạng thái online của app cắt (F-57)")
public class InternalDeviceController {

    private final UserDeviceService userDeviceService;
    private final CurrentUserService currentUserService;
    private SessionMonitoringService sessionMonitoringService;

    public InternalDeviceController(UserDeviceService userDeviceService, CurrentUserService currentUserService) {
        this.userDeviceService = userDeviceService;
        this.currentUserService = currentUserService;
    }

    @Autowired(required = false)
    public void setSessionMonitoringService(SessionMonitoringService sessionMonitoringService) {
        this.sessionMonitoringService = sessionMonitoringService;
    }

    @GetMapping
    @Operation(summary = "Máy đã đăng ký của tôi",
            description = "Đánh dấu máy đang gọi bằng current=true. Thợ không tự gỡ máy được (Q2 chốt 28/09) — liên hệ quản trị đại lý.",
            security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<UserDeviceResponse>> myDevices() {
        String sessionId = currentUserService.getCurrentJwt().map(jwt -> jwt.getClaimAsString("sid")).orElse(null);
        return ResponseEntity.ok(userDeviceService.listDevices(currentUserService.getCurrentUser(), sessionId));
    }

    @PostMapping("/heartbeat")
    @Operation(summary = "Heartbeat trạng thái online cho Client máy cắt",
            description = "Cập nhật last_seen_at (UTC) có giới hạn tần suất ghi DB; KHÔNG cập nhật last_login_at. Trả 401 SESSION_REVOKED nếu thiết bị đã bị thu hồi.",
            security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<HeartbeatResponse> heartbeat(
            @RequestBody(required = false) HeartbeatRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(sessionMonitoringService.recordInternalHeartbeat(request, extractClientIp(httpRequest)));
    }

    private static String extractClientIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String xff = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(xff)) {
            int comma = xff.indexOf(',');
            return (comma > 0 ? xff.substring(0, comma) : xff).trim();
        }
        return request.getRemoteAddr();
    }
}
