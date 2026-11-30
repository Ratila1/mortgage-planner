package dev.nosurprise.blacklist.config;

import dev.nosurprise.blacklist.common.ErrorCode;
import dev.nosurprise.blacklist.common.Problems;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Проверка служебного ключа для /internal/** (BLACKLIST.md §5). Сравнение за постоянное время
 * (MessageDigest.isEqual), чтобы ключ нельзя было подобрать по времени ответа. Ключ не задан — 401 на всё.
 */
public class ServiceKeyFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Service-Key";

    private final byte[] expected;
    private final Problems problems;

    public ServiceKeyFilter(String serviceKey, Problems problems) {
        this.expected = serviceKey.getBytes(StandardCharsets.UTF_8);
        this.problems = problems;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String provided = request.getHeader(HEADER);
        if (expected.length == 0 || provided == null
                || !MessageDigest.isEqual(expected, provided.getBytes(StandardCharsets.UTF_8))) {
            problems.write(response, HttpStatus.UNAUTHORIZED, ErrorCode.INVALID_SERVICE_KEY,
                    "service key required: " + HEADER, 0);
            return;
        }
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "service", null, AuthorityUtils.createAuthorityList("ROLE_SERVICE")));
        try {
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
