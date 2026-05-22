package edu.pswk.ricart.persistence;

import edu.pswk.ricart.infrastructure.persistence.UserCredentials;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class UserCredentialsTest {

    private static final UUID ID = UUID.randomUUID();
    private static final Instant NOW = Instant.now();

    @Test
    @DisplayName("6-arg constructor creates pre-verified credential with no email")
    public void sixArgConstructorCreatesPreVerified() {
        final UserCredentials creds = new UserCredentials(ID, "alice", "hash", "secret", "USER", NOW);
        assertTrue(creds.isEmailVerified());
        assertNull(creds.getEmail());
        assertNull(creds.getVerificationToken());
        assertEquals("alice", creds.getUsername());
        assertEquals("USER", creds.getRole());
    }

    @Test
    @DisplayName("9-arg constructor sets all fields")
    public void nineArgConstructorSetsAllFields() {
        final UserCredentials creds = new UserCredentials(
                ID, "bob", "hash2", "secret2", "ADMIN",
                "bob@example.com", false, "tok-123", NOW
        );
        assertEquals("bob", creds.getUsername());
        assertEquals("bob@example.com", creds.getEmail());
        assertEquals("tok-123", creds.getVerificationToken());
        assertEquals("ADMIN", creds.getRole());
        assertTrue(!creds.isEmailVerified());
    }

    @Test
    @DisplayName("markEmailVerified sets emailVerified and clears token")
    public void markEmailVerifiedSetsVerifiedAndClearsToken() {
        final UserCredentials creds = new UserCredentials(
                ID, "carol", "hash3", "secret3", "USER",
                "carol@example.com", false, "token-abc", NOW
        );
        creds.markEmailVerified();
        assertTrue(creds.isEmailVerified());
        assertNull(creds.getVerificationToken());
    }

    @Test
    @DisplayName("getId returns the UUID passed to the constructor")
    public void getIdReturnsCorrectUuid() {
        final UserCredentials creds = new UserCredentials(ID, "dave", "hash4", "secret4", "USER", NOW);
        assertEquals(ID, creds.getId());
    }
}
