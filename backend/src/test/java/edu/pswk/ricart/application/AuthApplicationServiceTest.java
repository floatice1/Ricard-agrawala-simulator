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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class AuthApplicationServiceTest {

    @Mock private TotpService totpService;
    @Mock private JwtService jwtService;
    @Mock private UserCredentialsRepository userCredentialsRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private TotpSecretCryptoService totpSecretCryptoService;
    @Mock private MailService mailService;

    private AuthApplicationService service;

    @BeforeEach
    public void setUp() {
        service = new AuthApplicationService(
                totpService, jwtService, userCredentialsRepository,
                passwordEncoder, totpSecretCryptoService, mailService
        );
    }

    // ── register ────────────────────────────────────────────────────────────

    @Test
    @DisplayName("register succeeds and returns QR URL when email is provided")
    public void register_succeeds_withEmail() {
        when(userCredentialsRepository.findByUsername("alice")).thenReturn(Optional.empty());
        when(totpService.generateSecretKey()).thenReturn("SECRET");
        when(totpSecretCryptoService.encrypt("SECRET")).thenReturn("ENC");
        when(passwordEncoder.encode("pass")).thenReturn("HASH");
        when(userCredentialsRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(totpService.generateQrCodeUrl("SECRET", "alice")).thenReturn("otpauth://totp/...");
        doNothing().when(mailService).sendVerificationEmail(anyString(), anyString(), anyString());

        final RegisterResponse response = service.register(
                new RegisterCommand("alice", "pass", null, "alice@example.com")
        );

        assertEquals("otpauth://totp/...", response.qrCodeUrl());
        verify(mailService).sendVerificationEmail(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("register succeeds without email — no verification mail sent")
    public void register_succeeds_withoutEmail() {
        when(userCredentialsRepository.findByUsername("bob")).thenReturn(Optional.empty());
        when(totpService.generateSecretKey()).thenReturn("SECRET");
        when(totpSecretCryptoService.encrypt("SECRET")).thenReturn("ENC");
        when(passwordEncoder.encode("pass")).thenReturn("HASH");
        when(userCredentialsRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(totpService.generateQrCodeUrl("SECRET", "bob")).thenReturn("otpauth://...");

        service.register(new RegisterCommand("bob", "pass", null, null));

        verify(mailService, never()).sendVerificationEmail(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("register throws ConflictException when username already exists")
    public void register_throwsConflict_whenUsernameExists() {
        final UserCredentials existing = stubCreds("alice", true);
        when(userCredentialsRepository.findByUsername("alice")).thenReturn(Optional.of(existing));

        assertThrows(ConflictException.class,
                () -> service.register(new RegisterCommand("alice", "pass", null, null)));
    }

    @Test
    @DisplayName("register throws IllegalArgumentException when username is blank")
    public void register_throwsIllegalArgument_whenUsernameBlank() {
        assertThrows(IllegalArgumentException.class,
                () -> service.register(new RegisterCommand("", "pass", null, null)));
    }

    @Test
    @DisplayName("register throws IllegalArgumentException when password is blank")
    public void register_throwsIllegalArgument_whenPasswordBlank() {
        assertThrows(IllegalArgumentException.class,
                () -> service.register(new RegisterCommand("alice", "", null, null)));
    }

    // ── login ───────────────────────────────────────────────────────────────

    @Test
    @DisplayName("login returns temp token when credentials are valid and email verified")
    public void login_returnsResponse_whenValid() {
        final UserCredentials creds = stubCreds("alice", true);
        when(userCredentialsRepository.findByUsername("alice")).thenReturn(Optional.of(creds));
        when(passwordEncoder.matches("pass", "HASH")).thenReturn(true);
        when(jwtService.generateTempToken("alice", "USER")).thenReturn("TEMP");

        final LoginResponse response = service.login(new LoginCommand("alice", "pass"));

        assertEquals("TEMP", response.tempToken());
        assertTrue(response.requiresMfa());
    }

    @Test
    @DisplayName("login throws UnauthorizedException when user not found")
    public void login_throwsUnauthorized_whenUserNotFound() {
        when(userCredentialsRepository.findByUsername("ghost")).thenReturn(Optional.empty());
        assertThrows(UnauthorizedException.class,
                () -> service.login(new LoginCommand("ghost", "pass")));
    }

    @Test
    @DisplayName("login throws UnauthorizedException when password is wrong")
    public void login_throwsUnauthorized_whenPasswordMismatch() {
        final UserCredentials creds = stubCreds("alice", true);
        when(userCredentialsRepository.findByUsername("alice")).thenReturn(Optional.of(creds));
        when(passwordEncoder.matches("wrong", "HASH")).thenReturn(false);

        assertThrows(UnauthorizedException.class,
                () -> service.login(new LoginCommand("alice", "wrong")));
    }

    @Test
    @DisplayName("login throws ForbiddenException when email not verified")
    public void login_throwsForbidden_whenEmailNotVerified() {
        final UserCredentials creds = stubCreds("alice", false);
        when(userCredentialsRepository.findByUsername("alice")).thenReturn(Optional.of(creds));
        when(passwordEncoder.matches("pass", "HASH")).thenReturn(true);

        assertThrows(ForbiddenException.class,
                () -> service.login(new LoginCommand("alice", "pass")));
    }

    // ── verifyMfa ───────────────────────────────────────────────────────────

    @Test
    @DisplayName("verifyMfa returns token pair when temp token and TOTP are valid")
    public void verifyMfa_returnsTokens_whenValid() {
        final UserCredentials creds = stubCreds("alice", true);
        when(jwtService.validateTempToken("TEMP")).thenReturn(true);
        when(jwtService.extractUserId("TEMP")).thenReturn("alice");
        when(userCredentialsRepository.findByUsername("alice")).thenReturn(Optional.of(creds));
        when(totpSecretCryptoService.decrypt("ENC")).thenReturn("RAW_SECRET");
        when(totpService.verifyCode("RAW_SECRET", 123456)).thenReturn(true);
        when(jwtService.generateAccessToken("alice", "USER")).thenReturn("ACCESS");
        when(jwtService.generateRefreshToken("alice", "USER")).thenReturn("REFRESH");

        final MfaVerificationResponse response =
                service.verifyMfa(new MfaVerificationCommand("TEMP", 123456));

        assertEquals("ACCESS", response.accessToken());
        assertEquals("REFRESH", response.refreshToken());
        assertEquals("alice", response.userId());
    }

    @Test
    @DisplayName("verifyMfa throws UnauthorizedException when temp token is invalid")
    public void verifyMfa_throwsUnauthorized_whenTempTokenInvalid() {
        when(jwtService.validateTempToken("BAD")).thenReturn(false);
        assertThrows(UnauthorizedException.class,
                () -> service.verifyMfa(new MfaVerificationCommand("BAD", 0)));
    }

    @Test
    @DisplayName("verifyMfa throws UnauthorizedException when TOTP code is wrong")
    public void verifyMfa_throwsUnauthorized_whenTotpInvalid() {
        final UserCredentials creds = stubCreds("alice", true);
        when(jwtService.validateTempToken("TEMP")).thenReturn(true);
        when(jwtService.extractUserId("TEMP")).thenReturn("alice");
        when(userCredentialsRepository.findByUsername("alice")).thenReturn(Optional.of(creds));
        when(totpSecretCryptoService.decrypt("ENC")).thenReturn("RAW_SECRET");
        when(totpService.verifyCode("RAW_SECRET", 0)).thenReturn(false);

        assertThrows(UnauthorizedException.class,
                () -> service.verifyMfa(new MfaVerificationCommand("TEMP", 0)));
    }

    // ── verifyEmail ─────────────────────────────────────────────────────────

    @Test
    @DisplayName("verifyEmail marks credentials as verified")
    public void verifyEmail_success() {
        final UserCredentials creds = new UserCredentials(
                UUID.randomUUID(), "alice", "HASH", "ENC", "USER",
                "alice@example.com", false, "tok-abc", Instant.now()
        );
        when(userCredentialsRepository.findByVerificationToken("tok-abc")).thenReturn(Optional.of(creds));
        when(userCredentialsRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertDoesNotThrow(() -> service.verifyEmail("tok-abc"));
        assertTrue(creds.isEmailVerified());
    }

    @Test
    @DisplayName("verifyEmail throws UnauthorizedException when token is blank")
    public void verifyEmail_throwsUnauthorized_whenTokenBlank() {
        assertThrows(UnauthorizedException.class, () -> service.verifyEmail(""));
    }

    @Test
    @DisplayName("verifyEmail throws UnauthorizedException when token not found")
    public void verifyEmail_throwsUnauthorized_whenTokenNotFound() {
        when(userCredentialsRepository.findByVerificationToken("bad-token")).thenReturn(Optional.empty());
        assertThrows(UnauthorizedException.class, () -> service.verifyEmail("bad-token"));
    }

    // ── refresh ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("refresh returns new access token for valid refresh token")
    public void refresh_returnsNewToken() {
        when(jwtService.validateRefreshToken("REFRESH_TOK")).thenReturn(true);
        when(jwtService.extractUserId("REFRESH_TOK")).thenReturn("alice");
        when(jwtService.extractRole("REFRESH_TOK")).thenReturn("USER");
        when(jwtService.generateAccessToken("alice", "USER")).thenReturn("NEW_ACCESS");

        final String token = service.refresh(new RefreshCommand("REFRESH_TOK"));
        assertEquals("NEW_ACCESS", token);
    }

    @Test
    @DisplayName("refresh throws UnauthorizedException when refresh token is invalid")
    public void refresh_throwsUnauthorized_whenTokenInvalid() {
        when(jwtService.validateRefreshToken("BAD")).thenReturn(false);
        assertThrows(UnauthorizedException.class, () -> service.refresh(new RefreshCommand("BAD")));
    }

    // ── helpers ─────────────────────────────────────────────────────────────

    private UserCredentials stubCreds(final String username, final boolean emailVerified) {
        return new UserCredentials(
                UUID.randomUUID(), username, "HASH", "ENC", "USER",
                username + "@example.com", emailVerified, emailVerified ? null : "tok",
                Instant.now()
        );
    }
}
