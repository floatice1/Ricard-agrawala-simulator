package edu.pswk.ricart.interfaces;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.pswk.ricart.application.AuthApplicationService;
import edu.pswk.ricart.application.dto.LoginResponse;
import edu.pswk.ricart.application.dto.MfaVerificationResponse;
import edu.pswk.ricart.application.dto.RegisterResponse;
import edu.pswk.ricart.application.exception.ConflictException;
import edu.pswk.ricart.application.exception.UnauthorizedException;
import edu.pswk.ricart.shared.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
public class AuthControllerTest {

    @Mock
    private AuthApplicationService authService;

    private MockMvc mockMvc;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    public void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new AuthController(authService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /api/auth/register returns 201 with QR URL")
    public void register_returns201() throws Exception {
        when(authService.register(any())).thenReturn(new RegisterResponse("otpauth://totp/test"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice","password":"Pass1234!"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.qrCodeUrl").value("otpauth://totp/test"));
    }

    @Test
    @DisplayName("POST /api/auth/register returns 409 when username already exists")
    public void register_returns409_onConflict() throws Exception {
        when(authService.register(any())).thenThrow(new ConflictException("Username already exists"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice","password":"Pass1234!"}
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("POST /api/auth/login returns 200 with temp token")
    public void login_returns200() throws Exception {
        when(authService.login(any())).thenReturn(new LoginResponse("TEMP_TOKEN", true));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice","password":"Pass1234!"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tempToken").value("TEMP_TOKEN"))
                .andExpect(jsonPath("$.requiresMfa").value(true));
    }

    @Test
    @DisplayName("POST /api/auth/login returns 401 on bad credentials")
    public void login_returns401_onBadCredentials() throws Exception {
        when(authService.login(any())).thenThrow(new UnauthorizedException("Invalid credentials"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice","password":"wrong"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /api/auth/verify-mfa returns 200 with tokens")
    public void verifyMfa_returns200() throws Exception {
        when(authService.verifyMfa(any())).thenReturn(
                new MfaVerificationResponse("alice", "USER", "ACCESS", "REFRESH")
        );

        mockMvc.perform(post("/api/auth/verify-mfa")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tempToken":"TEMP","totpCode":123456}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("ACCESS"))
                .andExpect(jsonPath("$.refreshToken").value("REFRESH"));
    }

    @Test
    @DisplayName("POST /api/auth/refresh returns 200 with new access token")
    public void refresh_returns200() throws Exception {
        when(authService.refresh(any())).thenReturn("NEW_ACCESS");

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken":"REFRESH"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("NEW_ACCESS"));
    }

    @Test
    @DisplayName("GET /api/auth/verify-email/{token} returns 200 on success")
    public void verifyEmail_returns200() throws Exception {
        doNothing().when(authService).verifyEmail("tok-abc");

        mockMvc.perform(get("/api/auth/verify-email/tok-abc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("Email verified successfully"));
    }

    @Test
    @DisplayName("GET /api/auth/verify-email/{token} returns 400 when token invalid")
    public void verifyEmail_returns400_whenTokenInvalid() throws Exception {
        doThrow(new IllegalArgumentException("Invalid or expired verification token"))
                .when(authService).verifyEmail("bad-token");

        mockMvc.perform(get("/api/auth/verify-email/bad-token"))
                .andExpect(status().isBadRequest());
    }
}
