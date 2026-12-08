package fpt.sportcentermanagement.modules.auth.mail;

import fpt.sportcentermanagement.common.enums.OtpPurpose;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

/**
 * Renders responsive HTML OTP emails and delivers them via configured SMTP (Gmail STARTTLS).
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final boolean mailEnabled;
    private final String fromAddress;
    private final String fromName;

    public EmailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${app.mail.enabled:false}") boolean mailEnabled,
            @Value("${spring.mail.username:}") String fromAddress,
            @Value("${app.mail.from-name:Sports Center Management}") String fromName) {
        this.mailSenderProvider = mailSenderProvider;
        this.mailEnabled = mailEnabled;
        this.fromAddress = fromAddress;
        this.fromName = fromName;
    }

    public void sendOtpEmail(String toEmail, String recipientName, String otpCode, OtpPurpose purpose, int expireMinutes) {
        String subject = buildSubject(purpose);
        String htmlBody = buildOtpHtml(recipientName, otpCode, purpose, expireMinutes);

        if (!mailEnabled) {
            log.debug("Mail delivery disabled (app.mail.enabled=false); skipped SMTP send for purpose={}", purpose);
            return;
        }

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || fromAddress == null || fromAddress.isBlank()) {
            log.warn("Mail sender or spring.mail.username is not configured; skipped SMTP send for purpose={}", purpose);
            return;
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(fromAddress.trim(), fromName);
            helper.setTo(toEmail);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);
            mailSender.send(message);
            log.info("Sent OTP email for purpose={} to {}", purpose, maskEmail(toEmail));
        } catch (MessagingException | UnsupportedEncodingException ex) {
            log.error("Failed to send OTP email for purpose={}", purpose, ex);
            throw new IllegalStateException("Unable to send verification email", ex);
        }
    }

    public String buildSubject(OtpPurpose purpose) {
        return switch (purpose) {
            case EMAIL_VERIFICATION -> "[Sports Center] Mã xác thực OTP đăng ký tài khoản";
            case PASSWORD_RESET -> "[Sports Center] Mã OTP đặt lại mật khẩu";
            case LOGIN_VERIFICATION -> "[Sports Center] Mã OTP xác thực đăng nhập";
        };
    }

    public String buildOtpHtml(String recipientName, String otpCode, OtpPurpose purpose, int expireMinutes) {
        String safeName = recipientName != null && !recipientName.isBlank()
                ? HtmlUtils.htmlEscape(recipientName.trim())
                : "bạn";
        String safeCode = HtmlUtils.htmlEscape(otpCode);
        String codeStyle = otpCode.length() <= 8
                ? "font-family:'Courier New',Courier,monospace;font-size:36px;font-weight:800;letter-spacing:10px;color:#0f172a;padding-left:10px;"
                : "font-family:'Courier New',Courier,monospace;font-size:15px;font-weight:700;letter-spacing:1px;color:#0f172a;word-break:break-all;";
        String title = switch (purpose) {
            case EMAIL_VERIFICATION -> "Xác thực địa chỉ email";
            case PASSWORD_RESET -> "Đặt lại mật khẩu tài khoản";
            case LOGIN_VERIFICATION -> "Xác thực phiên đăng nhập";
        };
        String intro = switch (purpose) {
            case EMAIL_VERIFICATION -> "Cảm ơn bạn đã tham gia <strong>Sports Center Management</strong>. Vui lòng nhập mã OTP bên dưới để hoàn tất xác thực email:";
            case PASSWORD_RESET -> "Chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản của bạn. Vui lòng sử dụng mã OTP bên dưới để tiếp tục:";
            case LOGIN_VERIFICATION -> "Vui lòng nhập mã OTP bên dưới để xác nhận phiên đăng nhập của bạn:";
        };

        return """
                <!DOCTYPE html>
                <html lang="vi">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <title>%s</title>
                </head>
                <body style="margin:0;padding:0;background-color:#f4f6f9;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;color:#1e293b;">
                  <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="background-color:#f4f6f9;padding:32px 16px;">
                    <tr>
                      <td align="center">
                        <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="max-width:520px;background-color:#ffffff;border-radius:16px;overflow:hidden;border:1px solid #e2e8f0;box-shadow:0 8px 24px rgba(15,23,42,0.06);">
                          <tr>
                            <td style="background-color:#0f172a;padding:28px 32px;text-align:left;">
                              <div style="display:inline-block;background-color:#10b981;color:#ffffff;font-size:11px;font-weight:700;letter-spacing:1.2px;text-transform:uppercase;padding:4px 10px;border-radius:999px;">
                                SPORTS CENTER
                              </div>
                              <h1 style="margin:12px 0 0 0;font-size:22px;line-height:1.3;font-weight:700;color:#ffffff;">
                                %s
                              </h1>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:32px;">
                              <p style="margin:0 0 12px 0;font-size:15px;line-height:1.6;color:#334155;">
                                Xin chào <strong>%s</strong>,
                              </p>
                              <p style="margin:0 0 24px 0;font-size:15px;line-height:1.6;color:#475569;">
                                %s
                              </p>
                              <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="margin:0 0 24px 0;">
                                <tr>
                                  <td align="center" style="background-color:#f8fafc;border:1.5px dashed #94a3b8;border-radius:12px;padding:22px 16px;">
                                    <div style="font-size:12px;text-transform:uppercase;letter-spacing:1.5px;color:#64748b;margin-bottom:8px;font-weight:600;">
                                      Mã xác thực của bạn
                                    </div>
                                    <div style="%s">
                                      %s
                                    </div>
                                  </td>
                                </tr>
                              </table>
                              <p style="margin:0 0 16px 0;font-size:14px;line-height:1.6;color:#475569;">
                                Mã OTP có hiệu lực trong <strong>%d phút</strong> và chỉ sử dụng được một lần.
                              </p>
                              <table role="presentation" width="100%%" cellspacing="0" cellpadding="0">
                                <tr>
                                  <td style="background-color:#fffbeb;border-left:4px solid #f59e0b;border-radius:8px;padding:12px 16px;font-size:13px;line-height:1.5;color:#92400e;">
                                    <strong>Lưu ý bảo mật:</strong> Không chia sẻ mã này cho bất kỳ ai, kể cả nhân viên trung tâm. Nếu bạn không thực hiện yêu cầu này, hãy bỏ qua email này.
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>
                          <tr>
                            <td style="background-color:#f8fafc;padding:20px 32px;border-top:1px solid #e2e8f0;text-align:center;font-size:12px;line-height:1.6;color:#94a3b8;">
                              Email tự động từ hệ thống <strong>Sports Center Management</strong>.<br/>
                              Vui lòng không trả lời trực tiếp email này.
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(title, title, safeName, intro, codeStyle, safeCode, expireMinutes);
    }

    private String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 2) {
            return "***" + (at >= 0 ? email.substring(at) : "");
        }
        return email.substring(0, 2) + "***" + email.substring(at);
    }
}
