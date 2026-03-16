package edu.pswk.ricart.security;

import edu.pswk.ricart.persistence.UserCredentials;
import edu.pswk.ricart.persistence.UserCredentialsRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * REST controller exposing authentication and multi-factor verification
 * endpoints used by the frontend application. The controller focuses on the
 * shape and semantics of the HTTP API; persistence and full business logic
 * will be refined in later iterations of the simulator.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final TotpService totpService;
    private final JwtService jwtService;
    private final UserCredentialsRepository userCredentialsRepository;
    private final PasswordEncoder passwordEncoder;
    private final TotpSecretCryptoService totpSecretCryptoService;

    private static final String DEFAULT_ROLE = "USER";

    /**
     * Creates a new controller instance wiring together the security services.
     *
     * @param totpService TOTP helper service
     * @param jwtService  JWT helper service
     * @param userCredentialsRepository credentials repository
     * @param passwordEncoder password encoder
     * @param totpSecretCryptoService AES crypto for TOTP secrets
     */
    public AuthController(
            final TotpService totpService,
            final JwtService jwtService,
            final UserCredentialsRepository userCredentialsRepository,
            final PasswordEncoder passwordEncoder,
            final TotpSecretCryptoService totpSecretCryptoService
    ) {
        this.totpService = Objects.requireNonNull(totpService, "totpService must not be null");
        this.jwtService = Objects.requireNonNull(jwtService, "jwtService must not be null");
        this.userCredentialsRepository = Objects.requireNonNull(userCredentialsRepository, "userCredentialsRepository must not be null");
        this.passwordEncoder = Objects.requireNonNull(passwordEncoder, "passwordEncoder must not be null");
        this.totpSecretCryptoService = Objects.requireNonNull(totpSecretCryptoService, "totpSecretCryptoService must not be null");
    }

    /**
     * Starts the registration flow by generating a new TOTP secret and
     * returning a QR code URL which can be rendered by the frontend.
     *
     * @param request registration request containing the username
     * @return response containing the QR code URL
     */
    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(@RequestBody final RegisterRequest request) {
        final String username = requireNonBlank(request.username(), "username");
        final String password = requireNonBlank(request.password(), "password");

        userCredentialsRepository.findByUsername(username).ifPresent(existing -> {
            throw new IllegalArgumentException("Username already exists");
        });

        final String secret = totpService.generateSecretKey();
        final String encryptedSecret = totpSecretCryptoService.encrypt(secret);
        final String passwordHash = passwordEncoder.encode(password);
        final String role = (request.role() == null || request.role().isBlank()) ? DEFAULT_ROLE : request.role();

        final UserCredentials entity = new UserCredentials(
                UUID.randomUUID(),
                username,
                passwordHash,
                encryptedSecret,
                role,
                Instant.now()
        );
        userCredentialsRepository.save(entity);

        final String qrCodeUrl = totpService.generateQrCodeUrl(secret, username);

        final RegisterResponse response = new RegisterResponse(qrCodeUrl);
        return ResponseEntity.ok(response);
    }

    /**
     * First step of the login flow. The endpoint validates the user
     * credentials and returns an object indicating that multi-factor
     * authentication is required. Actual validation is outside the scope of
     * this iteration and will be added later.
     *
     * @param request login request containing username and password
     * @return response indicating whether MFA is required
     */
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@RequestBody final LoginRequest request) {
        final String username = requireNonBlank(request.username(), "username");
        final String password = requireNonBlank(request.password(), "password");

        final UserCredentials creds = userCredentialsRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("Invalid credentials"));

        final boolean matches = passwordEncoder.matches(password, creds.getPasswordHash());
        if (!matches) {
            throw new IllegalArgumentException("Invalid credentials");
        }

        final String tempToken = jwtService.generateTempToken(creds.getUsername(), creds.getRole());
        return ResponseEntity.ok(new LoginResponse(tempToken, true));
    }

    /**
     * Second step of the login flow where the user submits a TOTP code.
     * For this iteration the TOTP verification logic is intentionally kept
     * minimal and assumes that the provided code is valid. Upon success a
     * pair of JWT tokens is issued.
     *
     * @param request MFA verification request
     * @return response containing access and refresh tokens
     */
    @PostMapping("/verify-mfa")
    public ResponseEntity<MfaVerificationResponse> verifyMfa(@RequestBody final MfaVerificationRequest request) {
        final String tempToken = requireNonBlank(request.tempToken(), "tempToken");
        final int totpCode = request.totpCode();

        if (!jwtService.validateTempToken(tempToken)) {
            throw new IllegalArgumentException("Invalid temp token");
        }

        final String username = jwtService.extractUserId(tempToken);
        final UserCredentials creds = userCredentialsRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        final String secret = totpSecretCryptoService.decrypt(creds.getTotpSecret());
        final boolean ok = totpService.verifyCode(secret, totpCode);
        if (!ok) {
            throw new IllegalArgumentException("Invalid TOTP code");
        }

        final String accessToken = jwtService.generateAccessToken(creds.getUsername(), creds.getRole());
        final String refreshToken = jwtService.generateRefreshToken(creds.getUsername(), creds.getRole());

        return ResponseEntity.ok(new MfaVerificationResponse(creds.getUsername(), creds.getRole(), accessToken, refreshToken));
    }

    /**
     * Issues a new access token based on a valid refresh token supplied by
     * the client.
     *
     * @param request refresh request containing the refresh token
     * @return response containing a new access token
     */
    @PostMapping("/refresh")
    public ResponseEntity<Map<String, String>> refresh(@RequestBody final RefreshRequest request) {
        final String userId = jwtService.extractUserId(request.refreshToken());
        final String newAccessToken = jwtService.generateToken(userId);
        final Map<String, String> body = Map.of("accessToken", newAccessToken);
        return ResponseEntity.ok(body);
    }

    /**
     * Response payload for registration containing the QR-code URL.
     *
     * @param qrCodeUrl URL that can be rendered as QR-code
     */
    public record RegisterResponse(String qrCodeUrl) {
    }

    /**
     * Request payload for the initial login step.
     *
     * @param username username
     * @param password raw password
     */
    public record LoginRequest(String username, String password) {
    }

    /**
     * Request payload for MFA verification.
     *
     * @param tempToken temporary login token
     * @param totpCode  time-based one-time password provided by the user
     */
    public record MfaVerificationRequest(String tempToken, int totpCode) {
    }

    /**
     * Response payload for MFA verification containing JWT tokens.
     *
     * @param accessToken  short-lived access token
     * @param refreshToken long-lived refresh token
     */
    public record MfaVerificationResponse(String userId, String role, String accessToken, String refreshToken) {
    }

    /**
     * Response payload for the initial login step.
     *
     * @param tempToken    temporary login token
     * @param requiresMfa  indicates that MFA must be completed
     */
    public record LoginResponse(String tempToken, boolean requiresMfa) {
    }

    /**
     * Request payload for registration.
     *
     * @param username username
     * @param password plaintext password
     * @param role optional role string, defaults to USER
     */
    public record RegisterRequest(String username, String password, String role) {
    }

    private String requireNonBlank(final String value, final String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return value;
    }

    /**
     * Request payload for token refresh.
     *
     * @param refreshToken refresh token issued previously
     */
    public record RefreshRequest(String refreshToken) {
    }
}

