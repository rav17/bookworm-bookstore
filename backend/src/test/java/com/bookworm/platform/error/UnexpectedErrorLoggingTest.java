package com.bookworm.platform.error;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.correlation.CorrelationIdConfig;
import com.bookworm.platform.correlation.CorrelationIds;
import com.bookworm.platform.security.SecurityConfig;
import com.bookworm.support.WebSliceSettings;
import com.bookworm.support.fixtures.FixtureController;
import com.bookworm.support.fixtures.FixtureSecurityConfig;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@WebSliceSettings
@WebMvcTest(FixtureController.class)
@Import({SecurityConfig.class, FixtureSecurityConfig.class, FixtureController.class, CorrelationIdConfig.class})
@ExtendWith(OutputCaptureExtension.class)
class UnexpectedErrorLoggingTest {

    private static final String CORRELATION_ID = "error-log-123456";
    private static final String REQUEST_VALUE = "REQUEST_VALUE_SECRET_2";
    private static final String EVENT_MESSAGE = "Unexpected failure; the caller received a generic 500";

    @Autowired
    private MockMvc mockMvc;

    private final Logger adviceLogger = (Logger) LoggerFactory.getLogger(ApiExceptionHandler.class);
    private final ListAppender<ILoggingEvent> events = new ListAppender<>();

    @BeforeEach
    void captureAdviceEvents() {
        events.start();
        adviceLogger.addAppender(events);
    }

    @AfterEach
    void releaseAdviceEvents() {
        adviceLogger.detachAppender(events);
        events.stop();
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("one sanitized ERROR event carries the response correlation id in ECS output")
    void unexpectedFailureIsLoggedOnceWithoutRequestOrExceptionData(CapturedOutput output) throws Exception {
        MvcResult result = mockMvc.perform(get("/fixture/boom")
                        .header(CorrelationIds.HEADER, CORRELATION_ID)
                        .param("private", REQUEST_VALUE))
                .andExpect(problem(ErrorCode.INTERNAL_ERROR))
                .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain(FixtureController.SENTINEL, REQUEST_VALUE);
        assertThat(result.getResponse().getHeader(CorrelationIds.HEADER)).isEqualTo(CORRELATION_ID);

        assertThat(events.list).hasSize(1);
        ILoggingEvent event = events.list.get(0);
        assertThat(event.getLevel()).isEqualTo(Level.ERROR);
        assertThat(event.getFormattedMessage()).isEqualTo(EVENT_MESSAGE);
        assertThat(event.getMDCPropertyMap()).containsEntry(CorrelationIds.MDC_KEY, CORRELATION_ID);

        String throwable = ThrowableProxyUtil.asString(event.getThrowableProxy());
        assertThat(throwable).contains(IllegalStateException.class.getName());
        assertThat(throwable)
                .doesNotContain(FixtureController.SENTINEL, REQUEST_VALUE, "java.lang.IllegalStateException: ");

        List<String> structuredEvents = output.getAll().lines()
                .filter(line -> line.contains("\"message\":\"" + EVENT_MESSAGE + "\""))
                .toList();
        assertThat(structuredEvents).hasSize(1);
        assertThat(structuredEvents.get(0))
                .contains("\"correlationId\":\"" + CORRELATION_ID + "\"")
                .doesNotContain(FixtureController.SENTINEL, REQUEST_VALUE);
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("unrelated integrity failures use the sanitized unexpected-error path")
    void dataIntegrityFailureIsSanitized(CapturedOutput output) throws Exception {
        MvcResult result = mockMvc.perform(get("/fixture/integrity")
                        .header(CorrelationIds.HEADER, CORRELATION_ID)
                        .param("private", REQUEST_VALUE))
                .andExpect(problem(ErrorCode.INTERNAL_ERROR))
                .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain(FixtureController.SENTINEL, REQUEST_VALUE, "DataIntegrityViolationException");
        assertThat(events.list).hasSize(1);
        ILoggingEvent event = events.list.get(0);
        assertThat(event.getLevel()).isEqualTo(Level.ERROR);
        assertThat(event.getMDCPropertyMap()).containsEntry(CorrelationIds.MDC_KEY, CORRELATION_ID);
        String throwable = ThrowableProxyUtil.asString(event.getThrowableProxy());
        assertThat(throwable).contains(DataIntegrityViolationException.class.getName());
        assertThat(throwable).doesNotContain(FixtureController.SENTINEL, REQUEST_VALUE);
        assertThat(output.getAll())
                .contains("\"correlationId\":\"" + CORRELATION_ID + "\"")
                .doesNotContain(FixtureController.SENTINEL, REQUEST_VALUE);
    }
}
