package com.example.svgmanager.service;

import com.example.svgmanager.dto.request.ConfirmResetPasswordRequest;
import com.example.svgmanager.dto.request.ForgotPasswordRequest;
import com.example.svgmanager.dto.request.ValidateResetTokenRequest;
import com.example.svgmanager.dto.response.ForgotPasswordResponse;
import com.example.svgmanager.dto.response.ResetPasswordResponse;
import com.example.svgmanager.dto.response.ValidateResetTokenResponse;

public interface PasswordResetService {

    ForgotPasswordResponse processForgotPassword(ForgotPasswordRequest request, String clientIp, String userAgent);

    ValidateResetTokenResponse validateResetToken(ValidateResetTokenRequest request, String clientIp);

    ResetPasswordResponse resetPassword(ConfirmResetPasswordRequest request, String clientIp, String userAgent);

    void cleanupExpiredTokens();
}
