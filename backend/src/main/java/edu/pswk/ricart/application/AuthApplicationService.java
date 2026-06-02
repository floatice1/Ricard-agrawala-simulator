package edu.pswk.ricart.application;

import edu.pswk.ricart.application.dto.LoginCommand;
import edu.pswk.ricart.application.dto.LoginResponse;
import edu.pswk.ricart.application.dto.MfaVerificationCommand;
import edu.pswk.ricart.application.dto.MfaVerificationResponse;
import edu.pswk.ricart.application.dto.RefreshCommand;
import edu.pswk.ricart.application.dto.RegisterCommand;
import edu.pswk.ricart.application.dto.RegisterResponse;
import edu.pswk.ricart.application.exception.ConflictException;
import edu.pswk.ricart.application.exception.ForbiddenException;
import edu.pswk.ricart.application.exception.UnauthorizedException;
import edu.pswk.ricart.infrastructure.persistence.UserCredentials;
import edu.pswk.ricart.infrastructure.persistence.UserCredentialsRepository;
import edu.pswk.ricart.infrastructure.security.JwtService;
import edu.pswk.ricart.infrastructure.security.TotpSecretCryptoService;
import edu.pswk.ricart.infrastructure.security.TotpService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Application service that orchestrates all authentication and registration
 * use cases. The REST controller delegates entirely to this class; it contains
 * no HTTP-level concerns (no {@code ResponseEntity}, no servlet types).
 */
@Service
public class AuthApplicationService {

    private static final String DEFAULT_ROLE = "USER";

    private final TotpService totpService;
    private final JwtService jwtService;
    private final UserCredentialsRepository userCredentialsRepository;
    private final PasswordEncoder passwordEncoder;
    private final TotpSecretCryptoService totpSecretCryptoService;
    private final MailService mailService;

    /**
     * Creates the service wiring in all required dependencies.
     *
     * @param totpService                 TOTP helper
     * @param jwtService                  JWT token helper
     * @param userCredentialsRepository   persistence port for user credentials
     * @param passwordEncoder             BCrypt encoder
     * @param totpSecretCryptoService     AES-GCM encryption for TOTP secrets
     * @param mailService                 mail port for sending verification emails
     */
    public AuthApplicationService(
            final TotpService totpService,
            final JwtService jwtService,
            final UserCredentialsRepository userCredentialsRepository,
            final PasswordEncoder passwordEncoder,
            final TotpSecretCryptoService totpSecretCryptoService,
            final MailService mailService
    ) {
        this.totpService                = Objects.requireNonNull(totpService);
        this.jwtService                 = Objects.requireNonNull(jwtService);
        this.userCredentialsRepository  = Objects.requireNonNull(userCredentialsRepository);
        this.passwordEncoder            = Objects.requireNonNull(passwordEncoder);
        this.totpSecretCryptoService    = Objects.requireNonNull(totpSecretCryptoService);
        this.mailService                = Objects.requireNonNull(mailService);
    }

    /**
     * Registers a new user: hashes the password, generates a TOTP secret,
     * persists the credentials, and returns a QR code URL for TOTP setup.
     *
     * @param command registration command
     * @return response with the QR code URL
     * @throws IllegalArgumentException if the username is already taken
     */
    public RegisterResponse register(final RegisterCommand command) {
        requireNonBlank(command.username(), "username");
        requireNonBlank(command.password(), "password");

        userCredentialsRepository.findByUsername(command.username()).ifPresent(existing -> {
            throw new ConflictException("Username already exists");
        });

        final String secret          = totpService.generateSecretKey();
        final String encryptedSecret = totpSecretCryptoService.encrypt(secret);
        final String passwordHash    = passwordEncoder.encode(command.password());
        final String role            = (command.role() == null || command.role().isBlank())
                                       ? DEFAULT_ROLE : command.role();

        final boolean hasEmail = command.email() != null && !command.email().isBlank();
        final String verificationToken = hasEmail ? UUID.randomUUID().toString() : null;

        userCredentialsRepository.save(new UserCredentials(
                UUID.randomUUID(),
                command.username(),
                passwordHash,
                encryptedSecret,
                role,
                command.email(),
                !hasEmail,
                verificationToken,
                Instant.now()
        ));

        if (hasEmail) {
            mailService.sendVerificationEmail(command.email(), command.username(), verificationToken);
        }

        return new RegisterResponse(totpService.generateQrCodeUrl(secret, command.username()));
    }

    /**
     * First login step: validates username/password and returns a short-lived
     * temporary token that must be completed with a valid TOTP code.
     *
     * @param command login command
     * @return response with a temporary token and {@code requiresMfa = true}
     * @throws IllegalArgumentException if credentials are invalid
     */
    public LoginResponse login(final LoginCommand command) {
        requireNonBlank(command.username(), "username");
        requireNonBlank(command.password(), "password");

        final UserCredentials creds = userCredentialsRepository
                .findByUsername(command.username())
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials"));

        if (!passwordEncoder.matches(command.password(), creds.getPasswordHash())) {
            throw new UnauthorizedException("Invalid credentials");
        }

        if (!creds.isEmailVerified()) {
            throw new ForbiddenException("Email address not yet verified. Check your inbox.");
        }

        final String tempToken = jwtService.generateTempToken(creds.getUsername(), creds.getRole());
        return new LoginResponse(tempToken, true);
    }

    /**
     * Second login step: validates the TOTP code and issues a JWT pair.
     *
     * @param command MFA verification command
     * @return response containing the access token and refresh token
     * @throws IllegalArgumentException if the temp token or TOTP code is invalid
     */
    public MfaVerificationResponse verifyMfa(final MfaVerificationCommand command) {
        requireNonBlank(command.tempToken(), "tempToken");

        if (!jwtService.validateTempToken(command.tempToken())) {
            throw new UnauthorizedException("Invalid or expired token");
        }

        final String username = jwtService.extractUserId(command.tempToken());
        final UserCredentials creds = userCredentialsRepository
                .findByUsername(username)
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials"));

        final String secret = totpSecretCryptoService.decrypt(creds.getTotpSecret());
        if (!totpService.verifyCode(secret, command.totpCode())) {
            throw new UnauthorizedException("Invalid TOTP code");
        }

        return new MfaVerificationResponse(
                creds.getUsername(),
                creds.getRole(),
                jwtService.generateAccessToken(creds.getUsername(), creds.getRole()),
                jwtService.generateRefreshToken(creds.getUsername(), creds.getRole())
        );
    }

    /**
     * Verifies an email address using the one-time token sent during registration.
     *
     * @param token one-time verification token
     * @throws IllegalArgumentException if the token is unknown or already consumed
     */
    public void verifyEmail(final String token) {
        if (token == null || token.isBlank()) {
            throw new UnauthorizedException("Verification token must not be blank");
        }
        final UserCredentials creds = userCredentialsRepository
                .findByVerificationToken(token)
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired verification token"));
        if (creds.getCreatedAt().isBefore(Instant.now().minus(Duration.ofHours(24)))) {
            throw new UnauthorizedException("Verification token has expired");
        }
        creds.markEmailVerified();
        userCredentialsRepository.save(creds);
    }

    /**
     * Issues a new access token in exchange for a valid refresh token.
     *
     * @param command refresh command
     * @return new access token string
     */
    public String refresh(final RefreshCommand command) {
        if (!jwtService.validateRefreshToken(command.refreshToken())) {
            throw new UnauthorizedException("Invalid or expired refresh token");
        }
        final String userId = jwtService.extractUserId(command.refreshToken());
        final String role = jwtService.extractRole(command.refreshToken());
        return jwtService.generateAccessToken(userId, role);
    }

    private void requireNonBlank(final String value, final String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
    }
}
