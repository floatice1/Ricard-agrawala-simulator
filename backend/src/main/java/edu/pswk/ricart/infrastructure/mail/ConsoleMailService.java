package edu.pswk.ricart.infrastructure.mail;

import edu.pswk.ricart.application.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Console mail service that prints verification links to the application log
 * instead of delivering real emails. Active whenever no SMTP provider is wired.
 */
@Service
public class ConsoleMailService implements MailService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ConsoleMailService.class);

    @Value("${app.frontend-base-url}")
    private String frontendBaseUrl;

    @Override
    public void sendVerificationEmail(final String toEmail, final String username, final String token) {
        LOGGER.info("""
                ==========================================
                EMAIL VERIFICATION (console mode)
                To:      {}
                User:    {}
                Link:    {}/?verifyToken={}
                ==========================================
                """, toEmail, username, frontendBaseUrl, token);
    }
}
