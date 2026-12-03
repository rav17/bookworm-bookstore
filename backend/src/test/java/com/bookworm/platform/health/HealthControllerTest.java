package com.bookworm.platform.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.platform.correlation.CorrelationIdConfig;
import com.bookworm.platform.error.ServiceUnavailableException;
import com.bookworm.platform.security.SecurityConfig;
import com.bookworm.support.WebSliceSettings;
import java.sql.SQLException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@WebSliceSettings
@WebMvcTest(controllers = HealthController.class)
@Import({SecurityConfig.class, CorrelationIdConfig.class})
class HealthControllerTest {

    private static final String[] LEAKS = {"jdbc", "postgres", "Exception", "SQL", "hunter2", "db.internal", "org."};

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HealthService healthService;

    @Test
    @DisplayName("anonymous GET /api/v1/health answers 200 with exactly {\"status\":\"UP\"}")
    void readyAnswersUp() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/json"))
                .andExpect(content().string("{\"status\":\"UP\"}"));
    }

    @Test
    @DisplayName("not ready answers 503 as a standard problem: code, correlation id, fixed title, no detail")
    void notReadyAnswersProblem() throws Exception {
        doThrow(new ServiceUnavailableException()).when(healthService).requireReady();

        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Content-Type", "application/problem+json"))
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
                .andExpect(jsonPath("$.title").value("Service unavailable"))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.correlationId").isNotEmpty())
                .andExpect(jsonPath("$.detail").doesNotExist());
    }

    @Test
    @DisplayName("the 503 body names no database, driver, host or exception, even when the cause does")
    void problemBodyLeaksNothing() throws Exception {
        SQLException driverFailure = new SQLException("jdbc:postgresql://db.internal:5432/bookworm?password=hunter2");
        doThrow(new ServiceUnavailableException(driverFailure)).when(healthService).requireReady();

        MvcResult result = mockMvc.perform(get("/api/v1/health")).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(503);
        assertThat(result.getResponse().getContentAsString()).doesNotContain(LEAKS);
    }

    @Test
    @DisplayName("the inbound correlation id is echoed in both the response header and the problem body")
    void correlationIdIsEchoed() throws Exception {
        doThrow(new ServiceUnavailableException()).when(healthService).requireReady();

        mockMvc.perform(get("/api/v1/health").header("X-Correlation-Id", "trace-abc-12345"))
                .andExpect(header().string("X-Correlation-Id", "trace-abc-12345"))
                .andExpect(jsonPath("$.correlationId").value("trace-abc-12345"));
    }
}
