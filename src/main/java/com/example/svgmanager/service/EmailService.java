package com.example.svgmanager.service;

public interface EmailService {

    void sendPasswordResetEmail(String toEmail, String recipientName, String resetToken);

    void sendPasswordResetSuccessEmail(String toEmail, String recipientName);
}
