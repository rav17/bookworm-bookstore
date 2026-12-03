package com.bookworm.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.correlation.CorrelationIds;
import com.bookworm.platform.error.ProblemFactory;
import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultMatcher;

/**
 * One definition of "this response is the standard problem for this code", so every test that
 * checks an error asserts the same things: status, media type, fixed title, the code, a
 * correlation id that matches the response header, and an instance that is the path alone.
 */
public final class ProblemAssertions {

    private ProblemAssertions() {}

    public static ResultMatcher problem(ErrorCode code) {
        return result -> assertProblem(result, code);
    }

    public static void assertProblem(MvcResult result, ErrorCode code) throws Exception {
        MockHttpServletResponse response = result.getResponse();
        String body = response.getContentAsString();

        assertThat(response.getStatus()).as("status of %s", body).isEqualTo(ProblemFactory.statusOf(code).value());
        assertThat(response.getContentType()).as("media type").startsWith("application/problem+json");

        Map<String, Object> json = JsonPath.parse(body).json();
        assertThat(json).containsEntry("type", "about:blank");
        assertThat(json).containsEntry("title", ProblemFactory.titleOf(code));
        assertThat(json).containsEntry("status", ProblemFactory.statusOf(code).value());
        assertThat(json).containsEntry("code", code.getValue());

        String headerId = response.getHeader(CorrelationIds.HEADER);
        assertThat(headerId).as("correlation id header").isNotNull();
        assertThat(CorrelationIds.isAcceptable(headerId)).isTrue();
        assertThat(json).containsEntry("correlationId", headerId);

        assertThat(json).containsEntry("instance", result.getRequest().getRequestURI());
        assertThat(json).as("no free-text detail").doesNotContainKey("detail");
    }
}
