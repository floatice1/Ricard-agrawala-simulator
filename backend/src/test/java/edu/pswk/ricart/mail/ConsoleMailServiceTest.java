package edu.pswk.ricart.mail;

import edu.pswk.ricart.infrastructure.mail.ConsoleMailService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

public class ConsoleMailServiceTest {

    private final ConsoleMailService service = new ConsoleMailService("http://localhost:5173");

    @Test
    @DisplayName("sendVerificationEmail logs without throwing")
    public void sendVerificationEmail_doesNotThrow() {
        assertDoesNotThrow(() ->
                service.sendVerificationEmail("user@example.com", "alice", "token-abc"));
    }

    @Test
    @DisplayName("sendVerificationEmail accepts different addresses and tokens")
    public void sendVerificationEmail_differentInputs() {
        assertDoesNotThrow(() ->
                service.sendVerificationEmail("other@test.org", "bob", "xyz-789"));
    }
}
