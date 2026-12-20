package com.example.svgmanager.controller.v2;

import com.example.svgmanager.dto.request.HeartbeatRequest;
import com.example.svgmanager.dto.response.HeartbeatResponse;
import com.example.svgmanager.dto.response.LoginSessionEventResponse;
import com.example.svgmanager.dto.response.PageResponse;
import com.example.svgmanager.dto.response.SessionSummaryV2Response;
import com.example.svgmanager.dto.response.UserDeviceResponse;
import com.example.svgmanager.dto.response.UserSessionDetailV2Response;
import com.example.svgmanager.service.SessionMonitoringService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

@RestController
@Tag(name = "Session & Presence V2", description = "API V2 giám sát phiên Keycloak realtime, heartbeat và lịch sử đăng nhập/đăng xuất")
@SecurityRequirement(name = "bearerAuth")
public class SessionMonitoringV2Controller {

    private final SessionMonitoringService sessionMonitoringService;

    public SessionMonitoringV2Controller(SessionMonitoringService sessionMonitoringService) {
        this.sessionMonitoringService = sessionMonitoringService;
    }

    @PostMapping("/api/v2/sessions/heartbeat")
    @Operation(summary = "Web Portal heartbeat",
            description = "Cập nhật last_seen_at (UTC) có rate-limit; KHÔNG cập nhật last_login_at.")
    public ResponseEntity<HeartbeatResponse> webHeartbeat(
            @RequestBody(required = false) HeartbeatRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(sessionMonitoringService.recordWebHeartbeat(request, extractClientIp(httpRequest)));
    }

    @PostMapping("/api/internal/v2/heartbeat")
    @Operation(summary = "Cutting App V2 heartbeat",
            description = "Alias V2 cho app cắt cập nhật last_seen_at (UTC). Bị DeviceSessionFilter chặn 401 SESSION_REVOKED nếu máy bị gỡ.")
    public ResponseEntity<HeartbeatResponse> internalV2Heartbeat(
            @RequestBody(required = false) HeartbeatRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(sessionMonitoringService.recordInternalHeartbeat(request, extractClientIp(httpRequest)));
    }

    @GetMapping("/api/v2/sessions/summary")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGENT')")
    @Operation(summary = "Tổng hợp trạng thái phiên & hiện diện realtime (ADMIN toàn hệ thống, AGENT theo đại lý mình)")
    public ResponseEntity<SessionSummaryV2Response> getSummary(
            @RequestParam(required = false) Long dealerId
    ) {
        return ResponseEntity.ok(sessionMonitoringService.getSummary(dealerId));
    }

    @GetMapping("/api/v2/sessions/login-history")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGENT')")
    @Operation(summary = "Lịch sử đăng nhập, đăng xuất, thu hồi phiên/thiết bị (API V2)")
    public ResponseEntity<PageResponse<LoginSessionEventResponse>> getLoginHistory(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) Long dealerId,
            @RequestParam(required = false) String clientType,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(sessionMonitoringService.getLoginHistory(
                q, username, userId, dealerId, clientType, eventType, result,
                parseUtcDateTime(from), parseUtcDateTime(to), page, size));
    }

    @GetMapping("/api/v2/sessions/login-history/export")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGENT')")
    @Operation(summary = "Xuất CSV lịch sử đăng nhập/phiên (API V2)")
    public ResponseEntity<byte[]> exportLoginHistory(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) Long dealerId,
            @RequestParam(required = false) String clientType,
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to
    ) {
        byte[] csv = sessionMonitoringService.exportLoginHistoryCsv(
                q, username, userId, dealerId, clientType, eventType, result,
                parseUtcDateTime(from), parseUtcDateTime(to));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"login-session-history.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }

    @GetMapping("/api/v2/sessions/users/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGENT')")
    @Operation(summary = "Chi tiết phiên Keycloak và thiết bị của một tài khoản")
    public ResponseEntity<UserSessionDetailV2Response> getUserSessionDetail(@PathVariable Long userId) {
        return ResponseEntity.ok(sessionMonitoringService.getUserSessionDetail(userId));
    }

    @GetMapping("/api/v2/sessions/me")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGENT', 'USER')")
    @Operation(summary = "Chi tiết phiên và danh sách thiết bị đang đăng nhập của chính tài khoản hiện tại")
    public ResponseEntity<UserSessionDetailV2Response> getMySessionDetail() {
        return ResponseEntity.ok(sessionMonitoringService.getMySessionDetail());
    }

    @DeleteMapping("/api/v2/sessions/me/devices/{deviceId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGENT', 'USER')")
    @Operation(summary = "Tự thu hồi một thiết bị đang đăng nhập của chính tài khoản hiện tại")
    public ResponseEntity<UserDeviceResponse> revokeMyDevice(@PathVariable Long deviceId) {
        return ResponseEntity.ok(sessionMonitoringService.revokeMyDevice(deviceId));
    }

    private static LocalDateTime parseUtcDateTime(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String trimmed = raw.trim();
        try {
            return OffsetDateTime.parse(trimmed).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(trimmed);
            } catch (DateTimeParseException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Định dạng thời gian ISO-8601 không hợp lệ: " + raw);
            }
        }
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
