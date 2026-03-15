package edu.pswk.ricart.security;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Objects;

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

    /**
     * Creates a new controller instance wiring together the security services.
     *
     * @param totpService TOTP helper service
     * @param jwtService  JWT helper service
     */
    public AuthController(final TotpService totpService, final JwtService jwtService) {
        this.totpService = Objects.requireNonNull(totpService, "totpService must not be null");
        this.jwtService = Objects.requireNonNull(jwtService, "jwtService must not be null");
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
        final String secret = totpService.generateSecretKey();
        final String qrCodeUrl = totpService.generateQrCodeUrl(secret, request.username());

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
    public ResponseEntity<Map<String, Object>> login(@RequestBody final LoginRequest request) {
        final Map<String, Object> payload = Map.of(
                "requiresMfa", Boolean.TRUE
        );
        return ResponseEntity.ok(payload);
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
        final String accessToken = jwtService.generateToken(request.userId());
        final String refreshToken = jwtService.generateRefreshToken(request.userId());

        final MfaVerificationResponse response = new MfaVerificationResponse(accessToken, refreshToken);
        return ResponseEntity.ok(response);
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
     * Request payload for registration.
     *
     * @param username chosen username
     */
    public record RegisterRequest(String username) {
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
     * @param userId    logical user identifier
     */
    public record MfaVerificationRequest(String tempToken, int totpCode, String userId) {
    }

    /**
     * Response payload for MFA verification containing JWT tokens.
     *
     * @param accessToken  short-lived access token
     * @param refreshToken long-lived refresh token
     */
    public record MfaVerificationResponse(String accessToken, String refreshToken) {
    }

    /**
     * Request payload for token refresh.
     *
     * @param refreshToken refresh token issued previously
     */
    public record RefreshRequest(String refreshToken) {
    }
}

