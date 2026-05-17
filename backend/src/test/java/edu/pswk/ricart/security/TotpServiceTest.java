package edu.pswk.ricart.security;

import edu.pswk.ricart.infrastructure.security.TotpService;
import com.warrenstrange.googleauth.GoogleAuthenticator;
import com.warrenstrange.googleauth.GoogleAuthenticatorConfig;
import com.warrenstrange.googleauth.GoogleAuthenticatorKey;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link TotpService}.
 */
public class TotpServiceTest {

    /**
     * Verifies that a secret key is generated and contains data.
     */
    @Test
    @DisplayName("generateSecretKey returns non-empty key")
    public void generateSecretKeyShouldReturnNonEmptyKey() {
        final TotpService service = new TotpService();

        final String secret = service.generateSecretKey();

        assertNotNull(secret, "Secret must not be null");
        assertFalse(secret.isBlank(), "Secret must not be blank");
    }

    /**
     * Verifies that the generated QR code URL contains the expected prefix.
     */
    @Test
    @DisplayName("generateQrCodeUrl returns otpauth URL")
    public void generateQrCodeUrlShouldReturnOtpauthUrl() {
        final TotpService service = new TotpService();
        final String secret = service.generateSecretKey();

        final String url = service.generateQrCodeUrl(secret, "alice@example.com");

        assertNotNull(url, "URL must not be null");
        assertTrue(url.startsWith("otpauth://totp/"), "URL must start with otpauth scheme");
    }

    /**
     * Verifies that a valid TOTP code is accepted and an invalid code is
     * rejected.
     */
    @Test
    @DisplayName("verifyCode accepts valid code and rejects invalid one")
    public void verifyCodeShouldValidateCodesCorrectly() {
        final GoogleAuthenticatorConfig config = new GoogleAuthenticatorConfig.GoogleAuthenticatorConfigBuilder()
                .build();
        final GoogleAuthenticator googleAuthenticator = new GoogleAuthenticator(config);
        final TotpService service = new TotpService(googleAuthenticator);

        final GoogleAuthenticatorKey key = googleAuthenticator.createCredentials();
        final String secret = key.getKey();
        final int validCode = googleAuthenticator.getTotpPassword(secret);

        final boolean validResult = service.verifyCode(secret, validCode);
        final boolean invalidResult = service.verifyCode(secret, validCode + 1);

        assertTrue(validResult, "Valid TOTP code should be accepted");
        assertFalse(invalidResult, "Invalid TOTP code should be rejected");
    }
}

