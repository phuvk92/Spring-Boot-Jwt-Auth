package com.example.svgmanager.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Web logout request payload (all fields optional for idempotency)")
public record LogoutRequest(
        @Schema(description = "Keycloak refresh token to revoke/end session")
        String refreshToken,

        @Schema(description = "Client type, defaults to WEB", example = "WEB")
        String clientType,

        @Schema(description = "Client version", example = "1.0.0")
        String clientVersion
) {
    public LogoutRequest() {
        this(null, "WEB", null);
    }
}
