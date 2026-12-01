package dev.nosurprise.auth.ratelimit;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Auth endpoints are brute-force limited by client IP. A denied request gets 429 + Retry-After;
 * if Redis is down the filter fails closed with 503 rather than letting the request through.
 */
class RateLimitFilterTest {

    private final RateLimiter limiter = mock(RateLimiter.class);
    private final RateLimitAuthProperties properties = new RateLimitAuthProperties();
    private final RateLimitFilter filter = new RateLimitFilter(limiter, properties, new ObjectMapper());

    @Test
    void deniedRequestGetsTooManyRequestsAndRetryAfter() throws Exception {
        given(limiter.tryAcquire("auth-login", "127.0.0.1", 10)).willReturn(RateLimitDecision.limited(42));

        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(postRequest("/api/auth/login"), response, chain);

        assertThat(chain.getRequest()).isNull();
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("42");
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        assertThat(response.getContentAsString()).contains("\"code\":\"RATE_LIMITED\"");
    }

    @Test
    void limiterFailureFailsClosedWithServiceUnavailable() throws Exception {
        given(limiter.tryAcquire(anyString(), anyString(), anyInt()))
                .willThrow(new IllegalStateException("redis is down"));

        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(postRequest("/api/auth/login"), response, chain);

        assertThat(chain.getRequest()).isNull();
        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getHeader("Retry-After")).isNull();
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        assertThat(response.getContentAsString()).contains("\"code\":\"RATE_LIMIT_UNAVAILABLE\"");
    }

    @Test
    void allowedRequestReachesTheChain() throws Exception {
        given(limiter.tryAcquire(anyString(), anyString(), anyInt())).willReturn(RateLimitDecision.allow());

        MockHttpServletRequest request = postRequest("/api/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void nonPostRequestsAreNotLimited() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/login");
        request.setRemoteAddr("127.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isSameAs(request);
        verifyNoInteractions(limiter);
    }

    @Test
    void postPathsOutsideTheProtectedSetAreNotLimited() throws Exception {
        MockHttpServletRequest request = postRequest("/api/auth/verify-email");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isSameAs(request);
        verifyNoInteractions(limiter);
    }

    @Test
    void eachProtectedPathUsesItsOwnLimit() throws Exception {
        given(limiter.tryAcquire(anyString(), anyString(), anyInt())).willReturn(RateLimitDecision.allow());

        filter.doFilter(postRequest("/api/auth/register"), new MockHttpServletResponse(), new MockFilterChain());

        verify(limiter).tryAcquire("auth-register", "127.0.0.1", properties.getRegisterPerMinute());
    }

    private static MockHttpServletRequest postRequest(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", uri);
        request.setRemoteAddr("127.0.0.1");
        return request;
    }
}
