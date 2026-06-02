package edu.pswk.ricart.infrastructure.mail;

import edu.pswk.ricart.application.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fallback mail service that prints verification links to the application log.
 * Active when no SMTP host is configured ({@code MAIL_HOST} not set).
 */
public class ConsoleMailService implements MailService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ConsoleMailService.class);

    private final String frontendBaseUrl;

    public ConsoleMailService(final String frontendBaseUrl) {
        this.frontendBaseUrl = frontendBaseUrl;
    }

    @Override
    public void sendVerificationEmail(final String toEmail, final String username, final String token) {
        LOGGER.info("""
                ==========================================
                EMAIL VERIFICATION (console mode)
                To:      {}
                User:    {}
                Link:    {}/verify-email?verifyToken={}
                ==========================================
                """, toEmail, username, frontendBaseUrl, token);
    }
}
