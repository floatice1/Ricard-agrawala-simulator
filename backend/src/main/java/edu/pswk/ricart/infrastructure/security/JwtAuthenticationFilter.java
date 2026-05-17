package edu.pswk.ricart.infrastructure.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Servlet filter that intercepts every HTTP request once and checks for a
 * JWT Bearer token in the {@code Authorization} header.
 *
 * <p>When a valid, non-expired access token is found the filter constructs a
 * {@link UsernamePasswordAuthenticationToken} with the user's ID as principal
 * and the role as a {@link SimpleGrantedAuthority}, then stores it in the
 * {@link SecurityContextHolder} so that downstream Spring Security checks pass.
 * Requests without a token (or with an invalid token) are left unauthenticated
 * and continue down the filter chain — Spring Security's authorisation rules
 * decide whether to reject them with 401/403.
 * </p>
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String AUTH_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String ROLE_PREFIX = "ROLE_";

    private final JwtService jwtService;

    /**
     * Creates the filter with the required JWT service dependency.
     *
     * @param jwtService service used to validate and parse tokens
     */
    public JwtAuthenticationFilter(final JwtService jwtService) {
        this.jwtService = jwtService;
    }

    /**
     * Inspects the {@code Authorization} header, validates the JWT and — when
     * valid — populates the {@link SecurityContextHolder} with the user's
     * identity and granted authorities.
     *
     * @param request     incoming HTTP request
     * @param response    HTTP response
     * @param filterChain remainder of the filter chain
     * @throws ServletException when a servlet error occurs
     * @throws IOException      when an I/O error occurs
     */
    @Override
    protected void doFilterInternal(
            final HttpServletRequest request,
            final HttpServletResponse response,
            final FilterChain filterChain
    ) throws ServletException, IOException {

        final String authHeader = request.getHeader(AUTH_HEADER);

        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        final String token = authHeader.substring(BEARER_PREFIX.length());

        if (!jwtService.validateToken(token)) {
            filterChain.doFilter(request, response);
            return;
        }

        final String userId = jwtService.extractUserId(token);
        final String role = jwtService.extractRole(token);

        final var authority = new SimpleGrantedAuthority(ROLE_PREFIX + role);
        final var authentication = new UsernamePasswordAuthenticationToken(
                userId, null, List.of(authority));

        SecurityContextHolder.getContext().setAuthentication(authentication);
        filterChain.doFilter(request, response);
    }
}
