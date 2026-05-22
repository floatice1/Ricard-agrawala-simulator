package edu.pswk.ricart.websocket;

import edu.pswk.ricart.infrastructure.security.JwtService;
import edu.pswk.ricart.infrastructure.websocket.JwtHandshakeInterceptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class JwtHandshakeInterceptorTest {

    @Mock private JwtService jwtService;
    @Mock private ServerHttpRequest request;
    @Mock private ServerHttpResponse response;
    @Mock private WebSocketHandler wsHandler;

    private JwtHandshakeInterceptor interceptor;

    @BeforeEach
    public void setUp() {
        interceptor = new JwtHandshakeInterceptor(jwtService);
    }

    @Test
    @DisplayName("beforeHandshake allows connection when token is valid")
    public void beforeHandshake_allowsValidToken() throws Exception {
        when(request.getURI()).thenReturn(URI.create("ws://localhost/ws/simulation?token=valid.jwt.token"));
        when(jwtService.validateToken("valid.jwt.token")).thenReturn(true);
        when(jwtService.extractUserId("valid.jwt.token")).thenReturn("alice");

        final Map<String, Object> attrs = new HashMap<>();
        final boolean result = interceptor.beforeHandshake(request, response, wsHandler, attrs);

        assertTrue(result);
        assertTrue(attrs.containsKey("userId"));
    }

    @Test
    @DisplayName("beforeHandshake rejects connection when token is invalid")
    public void beforeHandshake_rejectsInvalidToken() throws Exception {
        when(request.getURI()).thenReturn(URI.create("ws://localhost/ws/simulation?token=bad.token"));
        when(jwtService.validateToken("bad.token")).thenReturn(false);

        final Map<String, Object> attrs = new HashMap<>();
        final boolean result = interceptor.beforeHandshake(request, response, wsHandler, attrs);

        assertFalse(result);
        verify(response).setStatusCode(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("beforeHandshake rejects connection when no token is provided")
    public void beforeHandshake_rejectsMissingToken() throws Exception {
        when(request.getURI()).thenReturn(URI.create("ws://localhost/ws/simulation"));

        final Map<String, Object> attrs = new HashMap<>();
        final boolean result = interceptor.beforeHandshake(request, response, wsHandler, attrs);

        assertFalse(result);
        verify(response).setStatusCode(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("afterHandshake does not throw for any input")
    public void afterHandshake_doesNotThrow() {
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                interceptor.afterHandshake(request, response, wsHandler, null));
    }
}
