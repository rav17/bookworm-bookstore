package com.bookworm.platform.error;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.correlation.CorrelationIdConfig;
import com.bookworm.platform.security.SecurityConfig;
import com.bookworm.platform.web.BoundedBodyConfig;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.WebSliceSettings;
import com.bookworm.support.fixtures.FixtureController;
import com.bookworm.support.fixtures.FixtureSecurityConfig;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Every error a caller can trigger leaves as the one problem format (FR-011, FR-014, SC-004): the
 * right status and code, a fixed title, the correlation id of the request, the request path, and
 * nothing that describes the server's insides. One row per code that F-001 can trigger; the 413 row
 * joins with the body-size filter, which has its own test (BoundedBodyFilterTest).
 */
@WebSliceSettings
@WebMvcTest(FixtureController.class)
@Import({
    SecurityConfig.class,
    FixtureSecurityConfig.class,
    FixtureController.class,
    CorrelationIdConfig.class,
    BoundedBodyConfig.class
})
class ProblemFormatTest {

    // Distinctive values a careless handler would echo back; none may appear in any response.
    private static final String REJECTED_NUMBER = "-987654";
    private static final String WRONG_TYPE_VALUE = "many-wrong-type-value";

    private static final List<String> NEVER_IN_A_BODY = List.of(
            FixtureController.SENTINEL,
            REJECTED_NUMBER,
            WRONG_TYPE_VALUE,
            "Exception",
            "java.",
            "org.springframework",
            "com.bookworm",
            "jakarta.",
            "\tat ",
            "SELECT ",
            "jdbc:",
            "application.yml");

    @Autowired
    private MockMvc mockMvc;

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, String body) {
        return builder.with(CsrfCookie.valid()).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static void assertNoInternals(String body) {
        assertThat(body).doesNotContain(NEVER_IN_A_BODY.toArray(String[]::new));
    }

    static Stream<Arguments> rows() {
        return Stream.of(
                row("an empty body", ErrorCode.MALFORMED_REQUEST,
                        () -> json(post("/fixture/echo"), "")),
                row("truncated JSON", ErrorCode.MALFORMED_REQUEST,
                        () -> json(post("/fixture/echo"), "{\"name\":\"widget\",\"quantity\":")),
                row("a string where a number is expected", ErrorCode.MALFORMED_REQUEST,
                        () -> json(post("/fixture/echo"), "{\"name\":\"widget\",\"quantity\":\"" + WRONG_TYPE_VALUE + "\"}")),
                row("invalid values", ErrorCode.VALIDATION_FAILED,
                        () -> json(post("/fixture/echo"), "{\"name\":\"\",\"quantity\":" + REJECTED_NUMBER + "}")),
                row("an unsupported media type", ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                        () -> post("/fixture/echo").with(CsrfCookie.valid()).contentType(MediaType.TEXT_PLAIN).content("plain")),
                row("a verb the path does not support", ErrorCode.METHOD_NOT_ALLOWED,
                        () -> put("/fixture/echo").with(CsrfCookie.valid())),
                row("an unknown path", ErrorCode.NOT_FOUND,
                        () -> get("/fixture/does-not-exist")),
                row("a representation the endpoint cannot produce", ErrorCode.NOT_ACCEPTABLE,
                        () -> get("/fixture/protected").accept(MediaType.APPLICATION_XML)),
                row("an unexpected failure", ErrorCode.INTERNAL_ERROR,
                        () -> get("/fixture/boom")),
                row("an unrelated data integrity failure", ErrorCode.INTERNAL_ERROR,
                        () -> get("/fixture/integrity")),
                row("a method-security denial raised inside MVC", ErrorCode.ACCESS_DENIED,
                        () -> get("/fixture/admin")),
                row("an authentication failure raised inside MVC", ErrorCode.AUTHENTICATION_REQUIRED,
                        () -> get("/fixture/unauthenticated")));
    }

    private static Arguments row(String trigger, ErrorCode code, Supplier<MockHttpServletRequestBuilder> request) {
        return Arguments.of(trigger, code, request);
    }

    @ParameterizedTest(name = "{0} is {1}")
    @MethodSource("rows")
    @WithMockUser(roles = "USER")
    @DisplayName("each trigger is the standard problem for its code and describes nothing about the server")
    void eachTriggerIsTheStandardProblem(String trigger, ErrorCode code, Supplier<MockHttpServletRequestBuilder> request)
            throws Exception {
        MvcResult first = mockMvc.perform(request.get()).andExpect(problem(code)).andReturn();
        MvcResult second = mockMvc.perform(request.get()).andExpect(problem(code)).andReturn();

        String body = first.getResponse().getContentAsString();
        assertNoInternals(body);

        // Fixed per code: the same trigger twice gives the same title, and only the correlation id differs.
        String firstTitle = JsonPath.read(body, "$.title");
        String secondTitle = JsonPath.read(second.getResponse().getContentAsString(), "$.title");
        assertThat(secondTitle).isEqualTo(firstTitle);
        assertThat(second.getResponse().getHeader("X-Correlation-Id"))
                .isNotEqualTo(first.getResponse().getHeader("X-Correlation-Id"));
    }

    @Test
    @DisplayName("a validation failure names each offending field and why, never the rejected value")
    @WithMockUser(roles = "USER")
    void validationNamesFieldsNotValues() throws Exception {
        mockMvc.perform(json(post("/fixture/echo"), "{\"name\":\"\",\"quantity\":" + REJECTED_NUMBER + "}"))
                .andExpect(problem(ErrorCode.VALIDATION_FAILED))
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("name", "quantity")))
                .andExpect(jsonPath("$.errors[*].reason", not(hasItem(blankOrNullString()))))
                .andExpect(jsonPath("$.errors.length()").value(2));
    }

    @Test
    @DisplayName("a constraint on a plain parameter is reported by the parameter's name, without its value")
    @WithMockUser(roles = "USER")
    void parameterValidationNamesTheParameterNotTheValue() throws Exception {
        MvcResult result = mockMvc.perform(get("/fixture/page").param("size", REJECTED_NUMBER))
                .andExpect(problem(ErrorCode.VALIDATION_FAILED))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("size"))
                .andExpect(jsonPath("$.errors[0].reason", not(blankOrNullString())))
                .andReturn();
        assertNoInternals(result.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("a declared body over the default limit is the standard PAYLOAD_TOO_LARGE problem")
    @WithMockUser(roles = "USER")
    void declaredOversizeBodyIsTheStandardProblem() throws Exception {
        String oversizedName = "x".repeat(1_048_577);
        MvcResult result = mockMvc.perform(json(
                        post("/fixture/echo"),
                        "{\"name\":\"" + oversizedName + "\",\"quantity\":1}"))
                .andExpect(problem(ErrorCode.PAYLOAD_TOO_LARGE))
                .andReturn();

        assertNoInternals(result.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("a direct payload-size exception is the standard PAYLOAD_TOO_LARGE problem")
    @WithMockUser(roles = "USER")
    void directPayloadTooLargeExceptionIsTheStandardProblem() throws Exception {
        MvcResult result = mockMvc.perform(get("/fixture/oversized"))
                .andExpect(problem(ErrorCode.PAYLOAD_TOO_LARGE))
                .andReturn();

        assertNoInternals(result.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("a verb the path does not support keeps its Allow header")
    @WithMockUser(roles = "USER")
    void methodNotAllowedKeepsAllow() throws Exception {
        mockMvc.perform(put("/fixture/echo").with(CsrfCookie.valid()))
                .andExpect(problem(ErrorCode.METHOD_NOT_ALLOWED))
                .andExpect(header().string("Allow", containsString("POST")));
    }

    @Nested
    @DisplayName("without a user")
    class Anonymous {

        @Test
        @DisplayName("any non-public path, existing or not, is a 401 AUTHENTICATION_REQUIRED problem with nothing leaked")
        void anonymousIsAuthenticationRequired() throws Exception {
            for (String path : List.of("/fixture/protected", "/fixture/boom", "/does/not/exist")) {
                MvcResult result = mockMvc.perform(get(path))
                        .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED))
                        .andReturn();
                assertNoInternals(result.getResponse().getContentAsString());
            }
        }
    }
}
