package edu.pswk.ricart.infrastructure.mail;

import edu.pswk.ricart.application.MailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Development-mode mail service that prints verification links to the console
 * instead of delivering real emails. Active whenever no SMTP provider is wired.
 */
@Service
public class ConsoleMailService implements MailService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ConsoleMailService.class);

    @Override
    public void sendVerificationEmail(final String toEmail, final String username, final String token) {
        LOGGER.info("""
                ==========================================
                EMAIL VERIFICATION (console mode)
                To:      {}
                User:    {}
                Link:    http://localhost:8080/api/auth/verify-email/{}
                ==========================================
                """, toEmail, username, token);
    }
}
