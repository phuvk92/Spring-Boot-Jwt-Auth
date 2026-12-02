package com.example.svgmanager.service.impl;

import com.example.svgmanager.service.AuditLogService;
import com.example.svgmanager.service.EmailService;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;

@Service
public class EmailServiceImpl implements EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailServiceImpl.class);

    private final JavaMailSender mailSender;
    private final AuditLogService auditLogService;

    @Value("${app.base-url:${APP_BASE_URL:https://admin.pcut.vn}}")
    private String appBaseUrl;

    @Value("${app.mail.from-address:${MAIL_FROM_ADDRESS:no-reply@pcut.vn}}")
    private String mailFromAddress;

    @Value("${app.mail.from-name:${MAIL_FROM_NAME:PCUT}}")
    private String mailFromName;

    @Value("${app.password-reset.token-expiry-minutes:${PASSWORD_RESET_TOKEN_EXPIRY_MINUTES:15}}")
    private int tokenExpiryMinutes;

    @Value("${spring.mail.host:${SMTP_HOST:}}")
    private String smtpHost;

    public EmailServiceImpl(@Autowired(required = false) JavaMailSender mailSender,
                            @Autowired(required = false) AuditLogService auditLogService) {
        this.mailSender = mailSender;
        this.auditLogService = auditLogService;
    }

    @Async
    @Override
    public void sendPasswordResetEmail(String toEmail, String recipientName, String resetToken) {
        if (!StringUtils.hasText(toEmail)) {
            return;
        }

        String displayName = StringUtils.hasText(recipientName) ? recipientName.trim() : "Quý khách";
        String normalizedBaseUrl = appBaseUrl.endsWith("/") ? appBaseUrl.substring(0, appBaseUrl.length() - 1) : appBaseUrl;
        String resetUrl = normalizedBaseUrl + "/reset-password?token=" + resetToken;

        String subject = "[PCUT] Yêu cầu đặt lại mật khẩu tài khoản";
        String htmlContent = buildResetPasswordHtml(displayName, resetUrl, tokenExpiryMinutes);
        String plainTextContent = buildResetPasswordPlainText(displayName, resetUrl, tokenExpiryMinutes);

        sendEmailInternal(toEmail, subject, htmlContent, plainTextContent, "PASSWORD_RESET_EMAIL_SENT", "PASSWORD_RESET_EMAIL_FAILED");
    }

    @Async
    @Override
    public void sendPasswordResetSuccessEmail(String toEmail, String recipientName) {
        if (!StringUtils.hasText(toEmail)) {
            return;
        }

        String displayName = StringUtils.hasText(recipientName) ? recipientName.trim() : "Quý khách";
        String subject = "[PCUT] Mật khẩu tài khoản đã được thay đổi thành công";
        String htmlContent = buildResetSuccessHtml(displayName);
        String plainTextContent = buildResetSuccessPlainText(displayName);

        sendEmailInternal(toEmail, subject, htmlContent, plainTextContent, "PASSWORD_RESET_SUCCESS_EMAIL_SENT", "PASSWORD_RESET_SUCCESS_EMAIL_FAILED");
    }

    private void sendEmailInternal(String toEmail, String subject, String htmlContent, String plainTextContent,
                                   String successAction, String failureAction) {
        if (mailSender == null || !StringUtils.hasText(smtpHost)) {
            log.warn("[EMAIL_SERVICE] SMTP is not configured (SMTP_HOST is empty). Email to '{}' with subject '{}' was skipped. (Dev/Staging mock)",
                    maskEmail(toEmail), subject);
            if (auditLogService != null) {
                auditLogService.log("system", "SYSTEM", failureAction, "Email", null,
                        "SMTP not configured - simulated email to " + maskEmail(toEmail));
            }
            return;
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());

            helper.setFrom(mailFromAddress, mailFromName);
            helper.setTo(toEmail);
            helper.setSubject(subject);
            helper.setText(plainTextContent, htmlContent);

            mailSender.send(message);
            log.info("[EMAIL_SERVICE] Sent email successfully to '{}' with subject '{}'", maskEmail(toEmail), subject);

            if (auditLogService != null) {
                auditLogService.log("system", "SYSTEM", successAction, "Email", null,
                        "Email sent to " + maskEmail(toEmail));
            }
        } catch (Exception e) {
            log.error("[EMAIL_SERVICE] Failed to send email to '{}': {}", maskEmail(toEmail), e.getMessage());
            if (auditLogService != null) {
                auditLogService.log("system", "SYSTEM", failureAction, "Email", null,
                        "Failed to send email to " + maskEmail(toEmail) + ": " + e.getMessage());
            }
        }
    }

    private String buildResetPasswordHtml(String displayName, String resetUrl, int expiryMinutes) {
        return """
                <!DOCTYPE html>
                <html lang="vi">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>Đặt lại mật khẩu PCUT</title>
                </head>
                <body style="margin: 0; padding: 0; background-color: #F8FAFC; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color: #1E293B;">
                  <table width="100%" border="0" cellspacing="0" cellpadding="0" style="background-color: #F8FAFC; padding: 40px 16px;">
                    <tr>
                      <td align="center">
                        <table width="100%" border="0" cellspacing="0" cellpadding="0" style="max-width: 580px; background-color: #FFFFFF; border-radius: 12px; overflow: hidden; box-shadow: 0 4px 16px rgba(0, 0, 0, 0.06); border: 1px solid #E2E8F0;">
                          <!-- Header -->
                          <tr>
                            <td style="background: linear-gradient(135deg, #FF9A3D 0%, #E8590C 100%); padding: 32px 36px; text-align: left;">
                              <table width="100%" border="0" cellspacing="0" cellpadding="0">
                                <tr>
                                  <td>
                                    <div style="font-size: 26px; font-weight: 800; color: #FFFFFF; letter-spacing: -0.5px;">PCUT</div>
                                    <div style="font-size: 11px; color: rgba(255, 255, 255, 0.9); font-weight: 600; letter-spacing: 1.5px; margin-top: 4px;">PROFESSIONAL PPF CUTTING SOFTWARE</div>
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>
                          <!-- Body Content -->
                          <tr>
                            <td style="padding: 36px 36px 28px 36px;">
                              <h1 style="margin: 0 0 16px 0; font-size: 20px; font-weight: 700; color: #0F172A; line-height: 1.4;">Yêu cầu đặt lại mật khẩu</h1>
                              <p style="margin: 0 0 16px 0; font-size: 15px; line-height: 1.6; color: #334155;">
                                Xin chào <strong>%s</strong>,
                              </p>
                              <p style="margin: 0 0 24px 0; font-size: 15px; line-height: 1.6; color: #334155;">
                                Chúng tôi đã nhận được yêu cầu đặt lại mật khẩu cho tài khoản của bạn trên hệ thống <strong>PCUT</strong>. Vui lòng nhấn vào nút bên dưới để thiết lập mật khẩu mới:
                              </p>
                              <!-- Button -->
                              <table width="100%" border="0" cellspacing="0" cellpadding="0" style="margin: 28px 0;">
                                <tr>
                                  <td align="center">
                                    <a href="%s" target="_blank" style="display: inline-block; background: linear-gradient(135deg, #FF9A3D 0%, #E8590C 100%); color: #FFFFFF; text-decoration: none; font-size: 15px; font-weight: 700; padding: 14px 34px; border-radius: 8px; box-shadow: 0 4px 12px rgba(232, 89, 12, 0.35); text-align: center;">
                                      ĐẶT LẠI MẬT KHẨU
                                    </a>
                                  </td>
                                </tr>
                              </table>
                              <!-- Notice Box -->
                              <div style="background-color: #FFF7ED; border-left: 4px solid #F97316; padding: 14px 16px; border-radius: 6px; margin: 24px 0;">
                                <p style="margin: 0; font-size: 13.5px; line-height: 1.5; color: #9A3412;">
                                  <strong>Lưu ý:</strong> Đường dẫn này chỉ có hiệu lực trong vòng <strong>%d phút</strong> và chỉ được sử dụng một lần.
                                </p>
                              </div>
                              <p style="margin: 0 0 12px 0; font-size: 13.5px; line-height: 1.6; color: #64748B;">
                                Nếu nút trên không hoạt động, bạn có thể sao chép và dán liên kết sau vào trình duyệt:
                              </p>
                              <p style="margin: 0 0 24px 0; font-size: 12px; line-height: 1.5; word-break: break-all; color: #0284C7;">
                                <a href="%s" style="color: #0284C7; text-decoration: underline;">%s</a>
                              </p>
                              <hr style="border: none; border-top: 1px solid #E2E8F0; margin: 28px 0 20px 0;">
                              <p style="margin: 0; font-size: 13px; line-height: 1.6; color: #64748B;">
                                Nếu bạn không thực hiện yêu cầu này, vui lòng bỏ qua email. Mật khẩu hiện tại của bạn sẽ không bị thay đổi.
                              </p>
                            </td>
                          </tr>
                          <!-- Footer -->
                          <tr>
                            <td style="background-color: #F8FAFC; padding: 24px 36px; border-top: 1px solid #E2E8F0; text-align: center;">
                              <p style="margin: 0 0 6px 0; font-size: 13px; font-weight: 600; color: #475569;">Trân trọng,<br>PCUT Support Team</p>
                              <p style="margin: 0; font-size: 11px; color: #94A3B8;">Đây là email tự động, vui lòng không trả lời thư này.</p>
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(escapeHtml(displayName), resetUrl, expiryMinutes, resetUrl, resetUrl);
    }

    private String buildResetPasswordPlainText(String displayName, String resetUrl, int expiryMinutes) {
        return "Xin chào " + displayName + ",\n\n"
                + "Chúng tôi đã nhận được yêu cầu đặt lại mật khẩu cho tài khoản của bạn trên hệ thống PCUT.\n\n"
                + "Vui lòng mở liên kết sau để thiết lập mật khẩu mới:\n"
                + resetUrl + "\n\n"
                + "Đường dẫn này chỉ có hiệu lực trong vòng " + expiryMinutes + " phút và chỉ được sử dụng một lần.\n\n"
                + "Nếu bạn không thực hiện yêu cầu này, vui lòng bỏ qua email. Mật khẩu hiện tại của bạn sẽ không bị thay đổi.\n\n"
                + "Trân trọng,\n"
                + "PCUT Support Team";
    }

    private String buildResetSuccessHtml(String displayName) {
        return """
                <!DOCTYPE html>
                <html lang="vi">
                <head>
                  <meta charset="UTF-8">
                  <title>Mật khẩu đã được thay đổi thành công</title>
                </head>
                <body style="margin: 0; padding: 0; background-color: #F8FAFC; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color: #1E293B;">
                  <table width="100%" border="0" cellspacing="0" cellpadding="0" style="background-color: #F8FAFC; padding: 40px 16px;">
                    <tr>
                      <td align="center">
                        <table width="100%" border="0" cellspacing="0" cellpadding="0" style="max-width: 580px; background-color: #FFFFFF; border-radius: 12px; overflow: hidden; box-shadow: 0 4px 16px rgba(0, 0, 0, 0.06); border: 1px solid #E2E8F0;">
                          <tr>
                            <td style="background: linear-gradient(135deg, #10B981 0%, #059669 100%); padding: 28px 36px; text-align: left;">
                              <div style="font-size: 24px; font-weight: 800; color: #FFFFFF;">PCUT · Bảo Mật Tài Khoản</div>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding: 32px 36px;">
                              <h2 style="margin: 0 0 16px 0; font-size: 18px; color: #0F172A;">Mật khẩu đã được thay đổi thành công</h2>
                              <p style="margin: 0 0 16px 0; font-size: 14.5px; line-height: 1.6; color: #334155;">
                                Xin chào <strong>%s</strong>,
                              </p>
                              <p style="margin: 0 0 20px 0; font-size: 14.5px; line-height: 1.6; color: #334155;">
                                Mật khẩu tài khoản PCUT của bạn vừa được đặt lại thành công. Toàn bộ phiên đăng nhập cũ trên các thiết bị đã được thu hồi vì lý do bảo mật.
                              </p>
                              <p style="margin: 0; font-size: 13.5px; line-height: 1.6; color: #DC2626;">
                                Nếu bạn không thực hiện thay đổi này, vui lòng liên hệ ngay với quản trị viên hệ thống để bảo vệ tài khoản.
                              </p>
                            </td>
                          </tr>
                          <tr>
                            <td style="background-color: #F8FAFC; padding: 20px 36px; border-top: 1px solid #E2E8F0; text-align: center;">
                              <p style="margin: 0; font-size: 12px; color: #64748B;">Trân trọng, PCUT Security Team</p>
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(escapeHtml(displayName));
    }

    private String buildResetSuccessPlainText(String displayName) {
        return "Xin chào " + displayName + ",\n\n"
                + "Mật khẩu tài khoản PCUT của bạn vừa được đặt lại thành công.\n"
                + "Toàn bộ phiên đăng nhập cũ trên các thiết bị đã được thu hồi vì lý do bảo mật.\n\n"
                + "Nếu bạn không thực hiện thay đổi này, vui lòng liên hệ ngay với quản trị viên để bảo vệ tài khoản.\n\n"
                + "Trân trọng,\nPCUT Security Team";
    }

    private String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#x27;");
    }

    private String maskEmail(String email) {
        if (!StringUtils.hasText(email)) return "***";
        int atIndex = email.indexOf('@');
        if (atIndex <= 1) return "***" + (atIndex >= 0 ? email.substring(atIndex) : "");
        String local = email.substring(0, atIndex);
        String domain = email.substring(atIndex);
        return local.charAt(0) + "***" + local.charAt(local.length() - 1) + domain;
    }
}
