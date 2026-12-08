package com.bookworm.platform.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.correlation.CorrelationIds;
import java.net.URI;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class ProblemFactoryTest {

    private static final String CORRELATION_ID = "req-12345678";
    private static final Pattern CORRELATION_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{8,64}$");

    // data-model.md section 4: one fixed HTTP status per code
    private static final Map<ErrorCode, HttpStatus> EXPECTED_STATUS = Map.ofEntries(
            Map.entry(ErrorCode.AUTHENTICATION_REQUIRED, HttpStatus.UNAUTHORIZED),
            Map.entry(ErrorCode.INVALID_CREDENTIALS, HttpStatus.UNAUTHORIZED),
            Map.entry(ErrorCode.ACCESS_DENIED, HttpStatus.FORBIDDEN),
            Map.entry(ErrorCode.IDEMPOTENCY_KEY_REUSED, HttpStatus.UNPROCESSABLE_ENTITY),
            Map.entry(ErrorCode.PAYMENT_IN_PROGRESS, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.BUY_AGAIN_UNAVAILABLE, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST),
            Map.entry(ErrorCode.MALFORMED_REQUEST, HttpStatus.BAD_REQUEST),
            Map.entry(ErrorCode.UNSUPPORTED_MEDIA_TYPE, HttpStatus.UNSUPPORTED_MEDIA_TYPE),
            Map.entry(ErrorCode.METHOD_NOT_ALLOWED, HttpStatus.METHOD_NOT_ALLOWED),
            Map.entry(ErrorCode.NOT_FOUND, HttpStatus.NOT_FOUND),
            Map.entry(ErrorCode.RESOURCE_CONFLICT, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.PAYLOAD_TOO_LARGE, HttpStatus.CONTENT_TOO_LARGE),
            Map.entry(ErrorCode.SERVICE_UNAVAILABLE, HttpStatus.SERVICE_UNAVAILABLE),
            Map.entry(ErrorCode.INTERNAL_ERROR, HttpStatus.INTERNAL_SERVER_ERROR),
            Map.entry(ErrorCode.NOT_ACCEPTABLE, HttpStatus.NOT_ACCEPTABLE),
            Map.entry(ErrorCode.REQUEST_TIMEOUT, HttpStatus.REQUEST_TIMEOUT),
            Map.entry(ErrorCode.TOO_MANY_REQUESTS, HttpStatus.TOO_MANY_REQUESTS));

    private static MockHttpServletRequest request(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setRequestURI(path);
        request.setAttribute(CorrelationIds.REQUEST_ATTRIBUTE, CORRELATION_ID);
        return request;
    }

    @Test
    @DisplayName("the expected-status table covers every ErrorCode, so a new code forces a decision here")
    void tableCoversEveryCode() {
        assertThat(EXPECTED_STATUS.keySet()).isEqualTo(new HashSet<>(Arrays.asList(ErrorCode.values())));
    }

    @Test
    @DisplayName("orders conflict codes have stable and distinct titles")
    void orderErrorCodesHaveStableTitles() {
        assertThat(ProblemFactory.titleOf(ErrorCode.IDEMPOTENCY_KEY_REUSED))
                .isEqualTo("Idempotency key reused");
        assertThat(ProblemFactory.titleOf(ErrorCode.BUY_AGAIN_UNAVAILABLE))
                .isEqualTo("Buy Again unavailable");
        assertThat(ProblemFactory.titleOf(ErrorCode.PAYMENT_IN_PROGRESS))
                .isEqualTo("Payment in progress");
    }

    @ParameterizedTest
    @EnumSource(ErrorCode.class)
    @DisplayName("every code yields about:blank, its fixed status and title, and no detail")
    void everyCodeHasFixedShape(ErrorCode code) {
        ProblemDetail problem = ProblemFactory.create(code, request("/api/v1/books"));

        assertThat(problem.getType()).isEqualTo(URI.create("about:blank"));
        assertThat(problem.getStatus()).isEqualTo(EXPECTED_STATUS.get(code).value());
        assertThat(problem.getStatus()).isBetween(400, 599);
        assertThat(problem.getTitle()).isNotBlank();
        assertThat(problem.getDetail()).isNull();
        assertThat(problem.getProperties()).containsEntry("code", code.getValue());
        assertThat(ProblemFactory.statusOf(code)).isEqualTo(EXPECTED_STATUS.get(code));
        assertThat(ProblemFactory.titleOf(code)).isEqualTo(problem.getTitle());
    }

    @Test
    @DisplayName("titles are distinct per code")
    void titlesAreDistinct() {
        long distinct = Arrays.stream(ErrorCode.values())
                .map(ProblemFactory::titleOf)
                .distinct()
                .count();

        assertThat(distinct).isEqualTo(ErrorCode.values().length);
    }

    @ParameterizedTest
    @EnumSource(ErrorCode.class)
    @DisplayName("the title and detail never contain request-derived text")
    void titleDoesNotEchoTheRequest(ErrorCode code) {
        ProblemDetail first = ProblemFactory.create(code, request("/api/v1/books"));
        ProblemDetail second = ProblemFactory.create(code, request("/secret-token-9f3a"));

        assertThat(second.getTitle()).isEqualTo(first.getTitle());
        assertThat(second.getTitle()).doesNotContain("secret-token-9f3a");
        assertThat(second.getDetail()).isNull();
    }

    @Test
    @DisplayName("correlationId comes from the request attribute set by the correlation filter")
    void correlationIdFromRequest() {
        ProblemDetail problem = ProblemFactory.create(ErrorCode.NOT_FOUND, request("/x1"));

        assertThat(problem.getProperties()).containsEntry("correlationId", CORRELATION_ID);
    }

    @Test
    @DisplayName("a request that never passed the filter still gets a contract-valid correlationId")
    void correlationIdFallback() {
        MockHttpServletRequest unfiltered = new MockHttpServletRequest("GET", "/x1");

        ProblemDetail problem = ProblemFactory.create(ErrorCode.INTERNAL_ERROR, unfiltered);

        assertThat(problem.getProperties().get("correlationId"))
                .asString()
                .matches(CORRELATION_PATTERN);
    }

    @Test
    @DisplayName("a non-string correlation attribute is ignored, not trusted")
    void nonStringCorrelationAttributeIsIgnored() {
        MockHttpServletRequest odd = new MockHttpServletRequest("GET", "/x1");
        odd.setAttribute(CorrelationIds.REQUEST_ATTRIBUTE, 42);

        ProblemDetail problem = ProblemFactory.create(ErrorCode.INTERNAL_ERROR, odd);

        assertThat(problem.getProperties().get("correlationId"))
                .asString()
                .matches(CORRELATION_PATTERN);
    }

    @Test
    @DisplayName("instance is the request path only, never the query string")
    void instanceIsPathOnly() {
        MockHttpServletRequest request = request("/api/v1/books");
        request.setQueryString("token=hunter2&q=a");

        ProblemDetail problem = ProblemFactory.create(ErrorCode.NOT_FOUND, request);

        assertThat(problem.getInstance()).isEqualTo(URI.create("/api/v1/books"));
        assertThat(String.valueOf(problem.getInstance())).doesNotContain("hunter2");
    }

    @Test
    @DisplayName("a path that is not a valid URI reference never breaks error handling")
    void unparsablePathOmitsInstance() {
        MockHttpServletRequest request = request("/a b|c{d}");

        assertThatCode(() -> ProblemFactory.create(ErrorCode.NOT_FOUND, request)).doesNotThrowAnyException();
        assertThat(ProblemFactory.create(ErrorCode.NOT_FOUND, request).getInstance()).isNull();
    }

    @Test
    @DisplayName("serialises as application/problem+json with code and correlationId as top-level members")
    void serialisesAsProblemJson() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ProbeController()).build();

        mockMvc.perform(get("/probe").requestAttr(CorrelationIds.REQUEST_ATTRIBUTE, CORRELATION_ID))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value(ProblemFactory.titleOf(ErrorCode.NOT_FOUND)))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.instance").value("/probe"))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.correlationId").value(CORRELATION_ID))
                .andExpect(jsonPath("$.detail").doesNotExist())
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.properties").doesNotExist());
    }

    @Test
    @DisplayName("an in-flight payment uses the stable 409 Problem Details code")
    void paymentInProgressExceptionHasStableProblem() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new PaymentInProgressController())
                .setControllerAdvice(new ApiExceptionHandler())
                .build();

        mockMvc.perform(get("/payment-in-progress"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("PAYMENT_IN_PROGRESS"))
                .andExpect(jsonPath("$.title").value("Payment in progress"));
    }

    @RestController
    static class ProbeController {

        @GetMapping("/probe")
        ResponseEntity<ProblemDetail> probe(jakarta.servlet.http.HttpServletRequest request) {
            ProblemDetail problem = ProblemFactory.create(ErrorCode.NOT_FOUND, request);
            return ResponseEntity.status(problem.getStatus()).body(problem);
        }
    }

    @org.springframework.web.bind.annotation.RestController
    static class PaymentInProgressController {

        @org.springframework.web.bind.annotation.GetMapping("/payment-in-progress")
        void paymentInProgress() {
            throw new PaymentInProgressException();
        }
    }
}
