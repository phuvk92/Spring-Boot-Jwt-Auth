package com.example.svgmanager.service;

import com.example.svgmanager.dto.request.ChangePasswordRequest;
import com.example.svgmanager.dto.request.LoginRequest;
import com.example.svgmanager.dto.request.LogoutRequest;
import com.example.svgmanager.dto.request.RefreshTokenRequest;
import com.example.svgmanager.dto.request.UpdateProfileRequest;
import com.example.svgmanager.dto.response.AuthResponse;
import com.example.svgmanager.dto.response.MessageResponse;
import com.example.svgmanager.dto.response.UserResponse;

public interface AuthService {
    AuthResponse login(LoginRequest request);

    default AuthResponse login(LoginRequest request, String clientIp) {
        return login(request);
    }

    AuthResponse refreshToken(RefreshTokenRequest request);

    default MessageResponse logout(LogoutRequest request) {
        return logout(request, null);
    }

    default MessageResponse logout(LogoutRequest request, String clientIp) {
        return MessageResponse.of("Logged out successfully");
    }

    UserResponse getCurrentUser();
    UserResponse updateProfile(UpdateProfileRequest request);
    MessageResponse changePassword(ChangePasswordRequest request);
}
