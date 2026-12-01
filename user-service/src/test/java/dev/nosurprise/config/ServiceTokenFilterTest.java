package dev.nosurprise.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The internal API is authenticated only by X-Service-Token. An unset configured token must fail
 * closed (otherwise /internal/** would be open) and a valid token grants exactly ROLE_SERVICE.
 */
class ServiceTokenFilterTest {

    private static final String CONFIGURED_TOKEN = "test-service-token";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SecurityConfig.ProblemEntryPoint entryPoint = new SecurityConfig.ProblemEntryPoint(objectMapper);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void emptyConfiguredTokenFailsClosed() throws Exception {
        ServiceTokenFilter filter = new ServiceTokenFilter("", entryPoint);

        MockHttpServletRequest request = requestWithToken("");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNull();
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("\"code\":\"UNAUTHORIZED\"");
    }

    @Test
    void validTokenPassesThroughAsServiceAuthority() throws Exception {
        ServiceTokenFilter filter = new ServiceTokenFilter(CONFIGURED_TOKEN, entryPoint);

        MockHttpServletRequest request = requestWithToken(CONFIGURED_TOKEN);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(SecurityContextHolder.getContext().getAuthentication().getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_SERVICE");
    }

    @Test
    void invalidTokenIsRejected() throws Exception {
        ServiceTokenFilter filter = new ServiceTokenFilter(CONFIGURED_TOKEN, entryPoint);

        MockHttpServletRequest request = requestWithToken("another-service-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNull();
        assertThat(response.getStatus()).isEqualTo(401);
    }

    @Test
    void missingHeaderIsRejected() throws Exception {
        ServiceTokenFilter filter = new ServiceTokenFilter(CONFIGURED_TOKEN, entryPoint);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/v1/users/1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNull();
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
    }

    private static MockHttpServletRequest requestWithToken(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/v1/users/1");
        request.addHeader(ServiceTokenFilter.HEADER, token);
        return request;
    }
}
