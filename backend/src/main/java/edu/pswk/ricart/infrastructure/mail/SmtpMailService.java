package edu.pswk.ricart.infrastructure.mail;

import edu.pswk.ricart.application.MailService;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/**
 * SMTP mail service that sends real verification emails via {@link JavaMailSender}.
 * Active when {@code MAIL_HOST} is configured in the environment.
 */
public class SmtpMailService implements MailService {

    private static final Logger LOGGER = LoggerFactory.getLogger(SmtpMailService.class);

    private final JavaMailSender mailSender;
    private final String fromAddress;
    private final String frontendBaseUrl;

    public SmtpMailService(
            final JavaMailSender mailSender,
            final String fromAddress,
            final String frontendBaseUrl
    ) {
        this.mailSender      = mailSender;
        this.fromAddress     = fromAddress;
        this.frontendBaseUrl = frontendBaseUrl;
    }

    @Override
    public void sendVerificationEmail(final String toEmail, final String username, final String token) {
        final String verifyUrl = frontendBaseUrl + "/verify-email?verifyToken=" + token;
        try {
            final MimeMessage message = mailSender.createMimeMessage();
            final MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromAddress);
            helper.setTo(toEmail);
            helper.setSubject("Ricart-Agrawała Simulator — Weryfikacja adresu email");
            helper.setText(buildText(username, verifyUrl), buildHtml(username, verifyUrl));
            mailSender.send(message);
            LOGGER.info("Verification email sent to {} for user {}", toEmail, username);
        } catch (MessagingException ex) {
            LOGGER.error("Failed to send verification email to {} for user {}: {}",
                    toEmail, username, ex.getMessage(), ex);
        }
    }

    private String buildHtml(final String username, final String verifyUrl) {
        return """
                <!DOCTYPE html>
                <html lang="pl">
                <body style="margin:0;padding:0;background:#0F172A;font-family:sans-serif;">
                  <table width="100%%" cellpadding="0" cellspacing="0" role="presentation">
                    <tr><td align="center" style="padding:40px 16px;">
                      <table width="480" cellpadding="0" cellspacing="0" role="presentation"
                             style="background:#1E293B;border-radius:12px;overflow:hidden;">
                        <tr>
                          <td style="padding:32px 36px 0;">
                            <p style="margin:0 0 4px;font-size:12px;color:#6366F1;letter-spacing:.08em;text-transform:uppercase;">
                              Ricart-Agrawała Simulator
                            </p>
                            <h1 style="margin:0 0 20px;font-size:22px;color:#e2e8f0;">
                              Weryfikacja adresu email
                            </h1>
                          </td>
                        </tr>
                        <tr>
                          <td style="padding:0 36px 24px;color:#94a3b8;font-size:14px;line-height:1.6;">
                            <p style="margin:0 0 12px;">
                              Cześć <strong style="color:#e2e8f0;">%s</strong>,
                            </p>
                            <p style="margin:0 0 24px;">
                              Kliknij poniższy przycisk, aby zweryfikować adres email
                              i aktywować swoje konto.
                            </p>
                            <a href="%s"
                               style="display:inline-block;padding:12px 28px;background:#6366F1;
                                      color:#ffffff;border-radius:8px;text-decoration:none;
                                      font-size:14px;font-weight:600;">
                              Zweryfikuj email
                            </a>
                            <p style="margin:24px 0 0;font-size:12px;color:#475569;">
                              Jeśli nie zakładałeś konta, zignoruj tę wiadomość.<br>
                              Link wygaśnie po jednorazowym użyciu.
                            </p>
                          </td>
                        </tr>
                      </table>
                    </td></tr>
                  </table>
                </body>
                </html>
                """.formatted(username, verifyUrl);
    }

    private String buildText(final String username, final String verifyUrl) {
        return ("Cześć %s,\n\n"
                + "Kliknij poniższy link, aby zweryfikować adres email:\n\n"
                + "%s\n\n"
                + "Jeśli nie zakładałeś konta, zignoruj tę wiadomość.").formatted(username, verifyUrl);
    }
}
