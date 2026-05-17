package edu.pswk.ricart.config;

import edu.pswk.ricart.application.MailService;
import edu.pswk.ricart.infrastructure.mail.ConsoleMailService;
import edu.pswk.ricart.infrastructure.mail.SmtpMailService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Wires exactly one {@link MailService} implementation.
 * When {@code spring.mail.host} (i.e. {@code MAIL_HOST} env var) is set,
 * {@link SmtpMailService} is used; otherwise {@link ConsoleMailService} is the fallback.
 */
@Configuration
public class MailConfig {

    @Bean
    @ConditionalOnProperty(prefix = "spring.mail", name = "host")
    public MailService smtpMailService(
            final JavaMailSender mailSender,
            @Value("${mail.from}") final String fromAddress,
            @Value("${app.frontend-base-url}") final String frontendBaseUrl
    ) {
        return new SmtpMailService(mailSender, fromAddress, frontendBaseUrl);
    }

    @Bean
    @ConditionalOnMissingBean(MailService.class)
    public MailService consoleMailService(
            @Value("${app.frontend-base-url}") final String frontendBaseUrl
    ) {
        return new ConsoleMailService(frontendBaseUrl);
    }
}
