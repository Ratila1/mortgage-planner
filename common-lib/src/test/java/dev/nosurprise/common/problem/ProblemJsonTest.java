package dev.nosurprise.common.problem;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ProblemJsonTest {

    @Test
    void buildContainsTypeTitleStatusDetail() {
        Map<String, Object> body = ProblemJson.build(400, "Bad Request", "invalid field", Map.of());

        assertThat(body.get("type")).isEqualTo("about:blank");
        assertThat(body.get("title")).isEqualTo("Bad Request");
        assertThat(body.get("status")).isEqualTo(400);
        assertThat(body.get("detail")).isEqualTo("invalid field");
    }

    @Test
    void propertiesAreMergedIncludingCode() {
        Map<String, Object> body = ProblemJson.withCode(404, "Not Found", "loan not found", "LOAN_NOT_FOUND");

        assertThat(body.get("code")).isEqualTo("LOAN_NOT_FOUND");
        assertThat(body.get("status")).isEqualTo(404);
        assertThat(body).containsKey("type");
        assertThat(body).containsKey("title");
        assertThat(body).containsKey("detail");
    }

    @Test
    void nullPropertiesDoNotBreak() {
        Map<String, Object> body = ProblemJson.build(500, "Error", "boom", null);

        assertThat(body.get("status")).isEqualTo(500);
        assertThat(body).doesNotContainKey("code");
    }
}
