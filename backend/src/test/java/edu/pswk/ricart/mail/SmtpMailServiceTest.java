package edu.pswk.ricart.mail;

import edu.pswk.ricart.infrastructure.mail.SmtpMailService;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class SmtpMailServiceTest {

    @Mock private JavaMailSender mailSender;

    private SmtpMailService service;

    @BeforeEach
    public void setUp() {
        service = new SmtpMailService(mailSender, "noreply@test.local", "http://localhost:5173");
    }

    @Test
    @DisplayName("sendVerificationEmail creates and sends a MimeMessage")
    public void sendVerificationEmail_sendsMessage() throws Exception {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));

        service.sendVerificationEmail("user@example.com", "alice", "tok123");

        verify(mailSender).send(any(MimeMessage.class));
    }

    @Test
    @DisplayName("sendVerificationEmail logs error and does not throw when MessagingException occurs")
    public void sendVerificationEmail_catchesMessagingException() throws Exception {
        final MimeMessage badMessage = new MimeMessage((Session) null) {
            @Override
            public void setFrom(String address) throws MessagingException {
                throw new MessagingException("SMTP failure");
            }
        };
        when(mailSender.createMimeMessage()).thenReturn(badMessage);

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                service.sendVerificationEmail("user@example.com", "alice", "tok123"));
    }
}
