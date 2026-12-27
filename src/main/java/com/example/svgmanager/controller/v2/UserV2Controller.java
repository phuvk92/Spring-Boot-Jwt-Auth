package com.example.svgmanager.controller.v2;

import com.example.svgmanager.dto.request.UpdateAccountSupportRequest;
import com.example.svgmanager.dto.response.AccountSupportResponse;
import com.example.svgmanager.dto.response.ErrorResponse;
import com.example.svgmanager.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v2/users")
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "User Management V2", description = "API V2 quản trị thuộc tính tài khoản người dùng (Dành riêng cho ADMIN)")
public class UserV2Controller {

    private final UserService userService;

    public UserV2Controller(UserService userService) {
        this.userService = userService;
    }

    @PatchMapping("/{userId}/account-support")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Cập nhật nhanh trạng thái tài khoản hỗ trợ (ADMIN only)",
            description = "Cập nhật riêng cờ accountSupport của một tài khoản (USER hoặc AGENT) mà không làm thay đổi các thuộc tính khác. Từ chối tài khoản ADMIN hoặc người gọi không có quyền ADMIN."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Cập nhật trạng thái tài khoản hỗ trợ thành công",
                    content = @Content(schema = @Schema(implementation = AccountSupportResponse.class))),
            @ApiResponse(responseCode = "400", description = "Dữ liệu không hợp lệ (không phải boolean, null, hoặc tài khoản đích là ADMIN)",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Chưa xác thực",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Không có quyền ADMIN",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Không tìm thấy tài khoản người dùng",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<AccountSupportResponse> updateAccountSupport(
            @Parameter(description = "ID tài khoản người dùng", example = "123")
            @PathVariable Long userId,
            @Valid @RequestBody UpdateAccountSupportRequest request
    ) {
        return ResponseEntity.ok(userService.updateAccountSupport(userId, request.getAccountSupport()));
    }
}
