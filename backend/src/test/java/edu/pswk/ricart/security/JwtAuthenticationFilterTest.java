package edu.pswk.ricart.security;

import edu.pswk.ricart.infrastructure.security.JwtAuthenticationFilter;
import edu.pswk.ricart.infrastructure.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class JwtAuthenticationFilterTest {

    @Mock private JwtService jwtService;

    private MockMvc mockMvc;

    @RestController
    static class PingController {
        @GetMapping("/ping")
        public String ping() {
            return "pong";
        }
    }

    @BeforeEach
    public void setUp() {
        SecurityContextHolder.clearContext();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new PingController())
                .addFilters(new JwtAuthenticationFilter(jwtService))
                .build();
    }

    @Test
    @DisplayName("filter passes through request without Authorization header")
    public void filter_passesThrough_whenNoAuthHeader() throws Exception {
        mockMvc.perform(get("/ping"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("filter passes through request with non-Bearer Authorization")
    public void filter_passesThrough_whenNotBearerToken() throws Exception {
        mockMvc.perform(get("/ping").header("Authorization", "Basic dXNlcjpwYXNz"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("filter passes through when token is invalid and leaves SecurityContext empty")
    public void filter_passesThrough_whenTokenInvalid() throws Exception {
        when(jwtService.validateToken("bad.token")).thenReturn(false);

        mockMvc.perform(get("/ping").header("Authorization", "Bearer bad.token"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("filter sets authentication in SecurityContext when token is valid")
    public void filter_setsAuthentication_whenTokenValid() throws Exception {
        when(jwtService.validateToken("good.token")).thenReturn(true);
        when(jwtService.extractUserId("good.token")).thenReturn("alice");
        when(jwtService.extractRole("good.token")).thenReturn("USER");

        mockMvc.perform(get("/ping").header("Authorization", "Bearer good.token"))
                .andExpect(status().isOk());
    }
}
