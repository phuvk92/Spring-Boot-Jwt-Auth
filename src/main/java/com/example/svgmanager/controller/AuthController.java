package com.example.svgmanager.controller;

import com.example.svgmanager.dto.request.ChangePasswordRequest;
import com.example.svgmanager.dto.request.LoginRequest;
import com.example.svgmanager.dto.request.RefreshTokenRequest;
import com.example.svgmanager.dto.response.AuthResponse;
import com.example.svgmanager.dto.response.ErrorResponse;
import com.example.svgmanager.dto.response.MessageResponse;
import com.example.svgmanager.dto.response.UserResponse;
import com.example.svgmanager.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Endpoints for user login, token refresh, and user profile")
public class AuthController {

    private final AuthService authService;
    private final com.example.svgmanager.service.PasswordResetService passwordResetService;

    public AuthController(AuthService authService, com.example.svgmanager.service.PasswordResetService passwordResetService) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/login")
    @Operation(summary = "User login via Keycloak", description = "Authenticates user against Keycloak and returns JWT access and refresh tokens")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Authentication successful",
                    content = @Content(schema = @Schema(implementation = AuthResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request payload",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Invalid credentials",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Yêu cầu đặt lại mật khẩu qua email",
            description = "Gửi đường dẫn đặt lại mật khẩu đến email đã đăng ký. Phản hồi chung nhằm chống rà quét tài khoản (OWASP).")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Yêu cầu đã được tiếp nhận",
                    content = @Content(schema = @Schema(implementation = com.example.svgmanager.dto.response.ForgotPasswordResponse.class))),
            @ApiResponse(responseCode = "429", description = "Vượt quá tần suất yêu cầu cho phép (Rate limit / Cooldown)",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<com.example.svgmanager.dto.response.ForgotPasswordResponse> forgotPassword(
            @Valid @RequestBody com.example.svgmanager.dto.request.ForgotPasswordRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest
    ) {
        String clientIp = resolveClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        com.example.svgmanager.dto.response.ForgotPasswordResponse response = passwordResetService.processForgotPassword(request, clientIp, userAgent);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/reset-password/validate")
    @Operation(summary = "Kiểm tra tính hợp lệ của mã đặt lại mật khẩu",
            description = "Xác minh token chưa hết hạn và chưa được sử dụng trước khi hiển thị form nhập mật khẩu mới")
    public ResponseEntity<com.example.svgmanager.dto.response.ValidateResetTokenResponse> validateResetToken(
            @Valid @RequestBody com.example.svgmanager.dto.request.ValidateResetTokenRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest
    ) {
        String clientIp = resolveClientIp(httpRequest);
        com.example.svgmanager.dto.response.ValidateResetTokenResponse response = passwordResetService.validateResetToken(request, clientIp);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Thiết lập mật khẩu mới bằng mã token",
            description = "Cập nhật mật khẩu mới trên Keycloak & Database, thu hồi phiên làm việc cũ và các token còn lại")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Đặt lại mật khẩu thành công",
                    content = @Content(schema = @Schema(implementation = com.example.svgmanager.dto.response.ResetPasswordResponse.class))),
            @ApiResponse(responseCode = "400", description = "Token không hợp lệ, hết hạn hoặc mật khẩu không khớp",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<com.example.svgmanager.dto.response.ResetPasswordResponse> resetPassword(
            @Valid @RequestBody com.example.svgmanager.dto.request.ConfirmResetPasswordRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest
    ) {
        String clientIp = resolveClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        com.example.svgmanager.dto.response.ResetPasswordResponse response = passwordResetService.resetPassword(request, clientIp, userAgent);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Refresh JWT access token", description = "Generates a new access token using a valid refresh token")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Token refreshed successfully",
                    content = @Content(schema = @Schema(implementation = AuthResponse.class))),
            @ApiResponse(responseCode = "401", description = "Invalid or expired refresh token",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<AuthResponse> refreshToken(@Valid @RequestBody RefreshTokenRequest request) {
        AuthResponse response = authService.refreshToken(request);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get current authenticated user profile", description = "Returns profile details of currently logged-in user")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Current user profile retrieved successfully",
                    content = @Content(schema = @Schema(implementation = UserResponse.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized - Valid JWT token required",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<UserResponse> getCurrentUser() {
        UserResponse response = authService.getCurrentUser();
        return ResponseEntity.ok(response);
    }

    @PutMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Update current user profile", description = "Updates full name, phone number, and avatar for the authenticated user")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Profile updated successfully",
                    content = @Content(schema = @Schema(implementation = UserResponse.class))),
            @ApiResponse(responseCode = "400", description = "Validation error or invalid avatar format",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized - Valid JWT token required",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<UserResponse> updateCurrentUser(@Valid @RequestBody com.example.svgmanager.dto.request.UpdateProfileRequest request) {
        UserResponse response = authService.updateProfile(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/change-password")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Change password", description = "Allows authenticated user to change password")
    public ResponseEntity<MessageResponse> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        MessageResponse response = authService.changePassword(request);
        return ResponseEntity.ok(response);
    }

    private static String resolveClientIp(jakarta.servlet.http.HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isBlank()) {
            return xForwardedFor.split(",")[0].trim();
        }
        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isBlank()) {
            return xRealIp.trim();
        }
        return request.getRemoteAddr();
    }
}
