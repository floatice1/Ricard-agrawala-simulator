package edu.pswk.ricart.security;

import edu.pswk.ricart.infrastructure.security.JwtService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link JwtService}.
 */
public class JwtServiceTest {

    private static final String ISSUER = "test-issuer";
    private static final long ACCESS_VALIDITY_SECONDS = 60L;
    private static final long REFRESH_VALIDITY_SECONDS = 120L;
    private static final String SECRET = "this-is-a-test-secret-key-at-least-32-bytes";

    /**
     * Verifies that a generated token can be validated and that its subject
     * can be extracted.
     */
    @Test
    @DisplayName("generateToken produces a valid token")
    public void generateTokenShouldProduceValidToken() {
        final JwtService service = new JwtService(
                ISSUER,
                ACCESS_VALIDITY_SECONDS,
                REFRESH_VALIDITY_SECONDS,
                SECRET
        );

        final String token = service.generateToken("user-123");

        assertTrue(service.validateToken(token), "Generated token should be valid");
        assertEquals("user-123", service.extractUserId(token), "User identifier should match subject");
    }

    /**
     * Verifies that the validator returns false for malformed tokens.
     */
    @Test
    @DisplayName("validateToken rejects malformed token")
    public void validateTokenShouldRejectMalformedToken() {
        final JwtService service = new JwtService(
                ISSUER,
                ACCESS_VALIDITY_SECONDS,
                REFRESH_VALIDITY_SECONDS,
                SECRET
        );

        final boolean result = service.validateToken("not-a-jwt");

        assertFalse(result, "Malformed token must not be accepted");
    }
}

