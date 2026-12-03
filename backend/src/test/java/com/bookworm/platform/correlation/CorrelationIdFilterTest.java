package com.bookworm.platform.correlation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.FilterChain;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CorrelationIdFilterTest {

    private static final String HEADER = "X-Correlation-Id";

    private final CorrelationIdFilter filter = new CorrelationIdFilter();
    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/health");
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    static Stream<String> validIds() {
        return Stream.of("12345678", "abc.DEF_123-xyz", "a".repeat(64));
    }

    static Stream<String> invalidIds() {
        return Stream.of(
                "",
                "1234567",
                "a".repeat(65),
                "abcd efgh",
                "abcd;efgh",
                "abcd\nefgh",
                "abcdefgh\n",
                "abcdefgh\r\nX-Injected: 1",
                "abcd\u00e9fgh");
    }

    @ParameterizedTest
    @MethodSource("validIds")
    void keepsAValidInboundIdAndEchoesIt(String inbound) throws Exception {
        request.addHeader(HEADER, inbound);

        filter.doFilter(request, response, (req, res) -> {});

        assertThat(response.getHeader(HEADER)).isEqualTo(inbound);
        assertThat(request.getAttribute(CorrelationIds.REQUEST_ATTRIBUTE)).isEqualTo(inbound);
    }

    @ParameterizedTest
    @MethodSource("invalidIds")
    void replacesAnInvalidInboundIdWithAGeneratedUuid(String inbound) throws Exception {
        request.addHeader(HEADER, inbound);

        filter.doFilter(request, response, (req, res) -> {});

        String used = response.getHeader(HEADER);
        assertThat(used).isNotEqualTo(inbound);
        assertThat(UUID.fromString(used)).isNotNull();
        assertThat(request.getAttribute(CorrelationIds.REQUEST_ATTRIBUTE)).isEqualTo(used);
    }

    @Test
    void generatesAUuidWhenNoHeaderIsSent() throws Exception {
        filter.doFilter(request, response, (req, res) -> {});

        assertThat(UUID.fromString(response.getHeader(HEADER))).isNotNull();
    }

    @Test
    void generatesADifferentIdForEachRequestWithoutAHeader() throws Exception {
        MockHttpServletResponse other = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {});
        filter.doFilter(new MockHttpServletRequest("GET", "/x"), other, (req, res) -> {});

        assertThat(response.getHeader(HEADER)).isNotEqualTo(other.getHeader(HEADER));
    }

    @Test
    void setsTheLogContextDuringTheChainAndRemovesItAfterwards() throws Exception {
        request.addHeader(HEADER, "trace-12345678");
        List<String> seenInChain = new ArrayList<>();

        filter.doFilter(request, response, (req, res) -> seenInChain.add(MDC.get(CorrelationIds.MDC_KEY)));

        assertThat(seenInChain).containsExactly("trace-12345678");
        assertThat(MDC.get(CorrelationIds.MDC_KEY)).isNull();
    }

    @Test
    void removesTheLogContextEvenWhenTheChainThrows() {
        FilterChain failing = (req, res) -> {
            throw new IllegalStateException("boom");
        };

        assertThatThrownBy(() -> filter.doFilter(request, response, failing)).isInstanceOf(IllegalStateException.class);

        assertThat(MDC.get(CorrelationIds.MDC_KEY)).isNull();
    }

    @Test
    void putsTheHeaderOnTheResponseBeforeAnyLaterComponentRuns() throws Exception {
        List<String> headerSeenByChain = new ArrayList<>();

        filter.doFilter(request, response, (req, res) ->
                headerSeenByChain.add(((MockHttpServletResponse) res).getHeader(HEADER)));

        assertThat(headerSeenByChain).hasSize(1);
        assertThat(headerSeenByChain.get(0)).isEqualTo(response.getHeader(HEADER)).isNotBlank();
    }
}
