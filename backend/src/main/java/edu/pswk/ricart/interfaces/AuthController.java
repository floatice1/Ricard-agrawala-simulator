package edu.pswk.ricart.interfaces;

import edu.pswk.ricart.application.AuthApplicationService;
import edu.pswk.ricart.application.dto.LoginCommand;
import edu.pswk.ricart.application.dto.LoginResponse;
import edu.pswk.ricart.application.dto.MfaVerificationCommand;
import edu.pswk.ricart.application.dto.MfaVerificationResponse;
import edu.pswk.ricart.application.dto.RefreshCommand;
import edu.pswk.ricart.application.dto.RegisterCommand;
import edu.pswk.ricart.application.dto.RegisterResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Objects;

/**
 * Thin REST adapter for authentication endpoints. All business logic lives in
 * {@link AuthApplicationService}; this class only maps HTTP to commands and
 * wraps responses.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthApplicationService authService;

    /**
     * Creates the controller.
     *
     * @param authService application service that handles all auth use cases
     */
    public AuthController(final AuthApplicationService authService) {
        this.authService = Objects.requireNonNull(authService, "authService must not be null");
    }

    /**
     * Registers a new user and returns a TOTP QR code URL.
     */
    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(@RequestBody final RegisterCommand command) {
        return ResponseEntity.ok(authService.register(command));
    }

    /**
     * First login step: validates credentials and returns a temporary token.
     */
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@RequestBody final LoginCommand command) {
        return ResponseEntity.ok(authService.login(command));
    }

    /**
     * Second login step: validates the TOTP code and issues JWT tokens.
     */
    @PostMapping("/verify-mfa")
    public ResponseEntity<MfaVerificationResponse> verifyMfa(
            @RequestBody final MfaVerificationCommand command
    ) {
        return ResponseEntity.ok(authService.verifyMfa(command));
    }

    /**
     * Issues a new access token in exchange for a valid refresh token.
     */
    @PostMapping("/refresh")
    public ResponseEntity<Map<String, String>> refresh(@RequestBody final RefreshCommand command) {
        return ResponseEntity.ok(Map.of("accessToken", authService.refresh(command)));
    }
}
