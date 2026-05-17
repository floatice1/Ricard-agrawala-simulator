package edu.pswk.ricart.infrastructure.security;

import com.warrenstrange.googleauth.GoogleAuthenticator;
import com.warrenstrange.googleauth.GoogleAuthenticatorKey;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * Service providing Time-based One-Time Password (TOTP) utilities used for
 * multi-factor authentication according to RFC&nbsp;6238.
 * <p>
 * This service is responsible only for generating and verifying TOTP secrets
 * and codes. Persistence of the generated secrets must be handled by a
 * dedicated repository, ensuring they are stored securely in the database and
 * never written to application logs.
 * </p>
 */
@Service
public final class TotpService {

    private static final String OTPAUTH_SCHEME = "otpauth://totp/";
    private static final String ISSUER_LABEL = "Ricart-Agrawala-Simulator";

    private final GoogleAuthenticator googleAuthenticator;

    /**
     * Creates a new instance backed by the default
     * {@link GoogleAuthenticator} configuration.
     */
    public TotpService() {
        this(new GoogleAuthenticator());
    }

    /**
     * Creates a new instance with an explicitly provided
     * {@link GoogleAuthenticator}. This constructor is primarily intended for
     * testing where a custom configuration might be required.
     *
     * @param googleAuthenticator authenticator instance to use, must not be null
     */
    public TotpService(final GoogleAuthenticator googleAuthenticator) {
        this.googleAuthenticator = Objects.requireNonNull(googleAuthenticator, "googleAuthenticator must not be null");
    }

    /**
     * Generates a new secret key for a user that will be used to calculate
     * TOTP codes.
     *
     * @return newly generated secret key in Base32 encoding
     */
    public String generateSecretKey() {
        final GoogleAuthenticatorKey key = googleAuthenticator.createCredentials();
        return key.getKey();
    }

    /**
     * Builds a QR-code compatible URL in accordance with the
     * {@code otpauth://} URI scheme. The resulting URL can be rendered as
     * a QR code and scanned by authenticator applications such as
     * Google Authenticator or Authy.
     *
     * @param secret   TOTP secret in Base32 encoding
     * @param username logical username associated with the secret
     * @return URI string that can be encoded as a QR code
     */
    public String generateQrCodeUrl(final String secret, final String username) {
        final String nonNullSecret = Objects.requireNonNull(secret, "secret must not be null");
        final String nonNullUsername = Objects.requireNonNull(username, "username must not be null");

        final String label = urlEncode(ISSUER_LABEL + ":" + nonNullUsername);
        final String issuer = urlEncode(ISSUER_LABEL);
        final String encodedSecret = urlEncode(nonNullSecret);

        return OTPAUTH_SCHEME
                + label
                + "?secret=" + encodedSecret
                + "&issuer=" + issuer
                + "&algorithm=SHA1&digits=6&period=30";
    }

    /**
     * Verifies that a TOTP code supplied by the user is valid for the provided
     * secret key at the current point in time.
     *
     * @param secret secret key in Base32 encoding
     * @param code   TOTP code supplied by the user
     * @return {@code true} if the code is valid, {@code false} otherwise
     */
    public boolean verifyCode(final String secret, final int code) {
        final String nonNullSecret = Objects.requireNonNull(secret, "secret must not be null");
        return googleAuthenticator.authorize(nonNullSecret, code);
    }

    private String urlEncode(final String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}

