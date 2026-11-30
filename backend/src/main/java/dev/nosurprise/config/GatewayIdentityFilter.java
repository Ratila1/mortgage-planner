package dev.nosurprise.config;

import dev.nosurprise.common.problem.ErrorCode;
import dev.nosurprise.common.problem.ProblemJson;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

/**
 * Defense in depth: authorization always uses the JWT subject. When the gateway sent X-User-Id,
 * it must match the subject; a mismatch means the gateway was bypassed to impersonate a user → 401.
 */
public class GatewayIdentityFilter extends OncePerRequestFilter {

    public static final String USER_ID_HEADER = "X-User-Id";

    private final ObjectMapper objectMapper;

    public GatewayIdentityFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(USER_ID_HEADER);
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (header != null && !header.isBlank() && authentication instanceof JwtAuthenticationToken token) {
            String subject = token.getToken().getSubject();
            if (subject == null || !MessageDigest.isEqual(header.getBytes(StandardCharsets.UTF_8),
                    subject.getBytes(StandardCharsets.UTF_8))) {
                ProblemJson.write(objectMapper, response, HttpStatus.UNAUTHORIZED,
                        "identity header does not match the access token",
                        Map.of("code", ErrorCode.UNAUTHORIZED.name()));
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
