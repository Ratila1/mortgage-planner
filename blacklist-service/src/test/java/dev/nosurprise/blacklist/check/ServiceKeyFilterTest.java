package dev.nosurprise.blacklist.check;

import dev.nosurprise.blacklist.common.Problems;
import dev.nosurprise.blacklist.config.ServiceKeyFilter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** Служебный ключ внутреннего API (BLACKLIST.md §5). */
class ServiceKeyFilterTest {

    private final Problems problems = new Problems(JsonMapper.builder().build());

    @Test
    void correctKeyPasses() throws Exception {
        MockHttpServletResponse response = run("secret-key", "secret-key");
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void wrongOrMissingKeyIsRejected() throws Exception {
        assertThat(run("secret-key", "secret-kez").getStatus()).isEqualTo(401);
        assertThat(run("secret-key", null).getStatus()).isEqualTo(401);
        assertThat(run("secret-key", "").getContentAsString()).contains("INVALID_SERVICE_KEY");
    }

    @Test
    void blankConfiguredKeyRejectsEverything() throws Exception {
        assertThat(run("", "").getStatus()).isEqualTo(401);
        assertThat(run("", "anything").getStatus()).isEqualTo(401);
    }

    private MockHttpServletResponse run(String configured, String provided) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/internal/v1/checks");
        if (provided != null) {
            request.addHeader(ServiceKeyFilter.HEADER, provided);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        new ServiceKeyFilter(configured, problems).doFilter(request, response, new MockFilterChain());
        return response;
    }
}
