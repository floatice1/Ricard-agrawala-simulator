package edu.pswk.ricart.infrastructure.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Objects;

/**
 * Service responsible for issuing and validating JSON Web Tokens (JWT)
 * used by the simulator. Tokens are signed using the HS256 algorithm
 * and contain core claims such as subject, role, issued-at and expiry.
 */
@Service
public class JwtService {

    private static final String ROLE_CLAIM = "role";
    private static final String TOKEN_TYPE_CLAIM = "typ";
    private static final String TOKEN_TYPE_TEMP = "TEMP";
    private static final String TOKEN_TYPE_REFRESH = "REFRESH";
    private static final long TEMP_TOKEN_VALIDITY_SECONDS = 300L;
    private static final String DEFAULT_ROLE = "USER";

    private final String issuer;
    private final long accessTokenValiditySeconds;
    private final long refreshTokenValiditySeconds;
    private final String secret;

    private SecretKey signingKey;

    /**
     * Creates a new {@link JwtService} configured from Spring properties.
     *
     * @param issuer                    logical token issuer
     * @param accessTokenValiditySeconds access token validity in seconds
     * @param refreshTokenValiditySeconds refresh token validity in seconds
     * @param secret                    HMAC secret key material
     */
    public JwtService(
            @Value("${security.jwt.issuer}") final String issuer,
            @Value("${security.jwt.access-token-validity-seconds}") final long accessTokenValiditySeconds,
            @Value("${security.jwt.refresh-token-validity-seconds}") final long refreshTokenValiditySeconds,
            @Value("${security.jwt.secret}") final String secret
    ) {
        this.issuer = Objects.requireNonNull(issuer, "issuer must not be null");
        this.accessTokenValiditySeconds = accessTokenValiditySeconds;
        this.refreshTokenValiditySeconds = refreshTokenValiditySeconds;
        this.secret = Objects.requireNonNull(secret, "secret must not be null");
        initialiseSigningKey();
    }

    /**
     * Initialises the signing key after Spring has injected all properties.
     */
    @PostConstruct
    public void initialiseSigningKey() {
        final byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("JWT secret must be at least 256 bits (32 bytes)");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    /**
     * Generates a new access token for the given user identifier.
     *
     * @param userId identifier of the authenticated user
     * @return signed JWT string
     */
    public String generateToken(final String userId) {
        return generateAccessToken(userId, DEFAULT_ROLE);
    }

    /**
     * Generates a new refresh token for the given user identifier.
     *
     * @param userId identifier of the authenticated user
     * @return signed refresh JWT string
     */
    public String generateRefreshToken(final String userId) {
        return generateRefreshToken(userId, DEFAULT_ROLE);
    }

    /**
     * Generates an access token for the given user and role.
     *
     * @param userId user identifier (sub)
     * @param role   role claim value
     * @return signed JWT string
     */
    public String generateAccessToken(final String userId, final String role) {
        return generateTokenInternal(userId, role, accessTokenValiditySeconds, null);
    }

    /**
     * Generates a refresh token for the given user and role.
     *
     * @param userId user identifier (sub)
     * @param role   role claim value
     * @return signed JWT string
     */
    public String generateRefreshToken(final String userId, final String role) {
        return generateTokenInternal(userId, role, refreshTokenValiditySeconds, TOKEN_TYPE_REFRESH);
    }

    /**
     * Generates a short-lived temporary token used between password verification and MFA.
     *
     * @param userId user identifier (sub)
     * @param role   role claim value
     * @return signed JWT string valid for 5 minutes
     */
    public String generateTempToken(final String userId, final String role) {
        return generateTokenInternal(userId, role, TEMP_TOKEN_VALIDITY_SECONDS, TOKEN_TYPE_TEMP);
    }

    /**
     * Validates a temporary MFA token.
     *
     * @param token JWT string to validate
     * @return {@code true} if token is a valid, unexpired temp token
     */
    public boolean validateTempToken(final String token) {
        try {
            final Jws<Claims> jws = parse(token);
            final Claims claims = jws.getPayload();
            final String typ = claims.get(TOKEN_TYPE_CLAIM, String.class);
            if (!TOKEN_TYPE_TEMP.equals(typ)) {
                return false;
            }
            final Date expiration = claims.getExpiration();
            return expiration != null && expiration.toInstant().isAfter(Instant.now());
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /**
     * Validates the structure and signature of the given JWT token.
     *
     * @param token JWT string to be validated
     * @return {@code true} if the token is valid and not expired, {@code false} otherwise
     */
    public boolean validateToken(final String token) {
        try {
            final Jws<Claims> jws = parse(token);
            final Claims claims = jws.getPayload();
            final String typ = claims.get(TOKEN_TYPE_CLAIM, String.class);
            if (TOKEN_TYPE_TEMP.equals(typ) || TOKEN_TYPE_REFRESH.equals(typ)) {
                return false;
            }
            final Date expiration = claims.getExpiration();
            return expiration == null || expiration.toInstant().isAfter(Instant.now());
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /**
     * Validates that the given token is a valid, unexpired refresh token.
     *
     * @param token JWT string to validate
     * @return {@code true} if token is a valid refresh token
     */
    public boolean validateRefreshToken(final String token) {
        try {
            final Jws<Claims> jws = parse(token);
            final Claims claims = jws.getPayload();
            final String typ = claims.get(TOKEN_TYPE_CLAIM, String.class);
            if (!TOKEN_TYPE_REFRESH.equals(typ)) {
                return false;
            }
            final Date expiration = claims.getExpiration();
            return expiration != null && expiration.toInstant().isAfter(Instant.now());
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /**
     * Extracts the user identifier (subject) from the given JWT.
     *
     * @param token JWT string
     * @return subject claim representing the user identifier
     * @throws IllegalArgumentException if the token cannot be parsed
     */
    public String extractUserId(final String token) {
        final Jws<Claims> jws = parse(token);
        return jws.getPayload().getSubject();
    }

    /**
     * Extracts the role claim from the given JWT.
     *
     * @param token JWT string
     * @return role string, or {@code "USER"} if the claim is absent
     */
    public String extractRole(final String token) {
        final Jws<Claims> jws = parse(token);
        final String role = jws.getPayload().get(ROLE_CLAIM, String.class);
        return role != null ? role : DEFAULT_ROLE;
    }

    private String generateTokenInternal(
            final String userId,
            final String role,
            final long validitySeconds,
            final String tokenType
    ) {
        final Instant now = Instant.now();
        final Instant expiry = now.plusSeconds(validitySeconds);

        final var builder = Jwts.builder()
                .subject(userId)
                .claim(ROLE_CLAIM, role)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .issuer(issuer);

        if (tokenType != null && !tokenType.isBlank()) {
            builder.claim(TOKEN_TYPE_CLAIM, tokenType);
        }

        return builder.signWith(signingKey).compact();
    }

    private Jws<Claims> parse(final String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token);
    }
}

