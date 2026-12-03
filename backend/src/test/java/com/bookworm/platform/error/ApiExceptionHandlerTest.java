package com.bookworm.platform.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.correlation.CorrelationIds;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Covers only what the foundation advice adds on its own. The full table of codes is proven
 * end to end by ProblemFormatTest once the security chain and fixtures exist.
 */
class ApiExceptionHandlerTest {

    private static final String CORRELATION_ID = "req-12345678";
    private static final String LEAK = "jdbc:postgresql://db.internal:5432/bookworm";

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ProbeController())
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    @DisplayName("an unreachable dependency becomes a 503 SERVICE_UNAVAILABLE problem that leaks nothing")
    void serviceUnavailable() throws Exception {
        MvcResult result = mockMvc.perform(get("/unavailable").requestAttr(CorrelationIds.REQUEST_ATTRIBUTE, CORRELATION_ID))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
                .andExpect(jsonPath("$.title").value(ProblemFactory.titleOf(ErrorCode.SERVICE_UNAVAILABLE)))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.correlationId").value(CORRELATION_ID))
                .andExpect(jsonPath("$.detail").doesNotExist())
                .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("jdbc")
                .doesNotContain("db.internal")
                .doesNotContain("IllegalStateException");
    }

    @Test
    @DisplayName("a standard MVC failure also carries code and correlationId, keeps its Allow header, and drops Spring's detail")
    void standardMvcProblemIsEnriched() throws Exception {
        mockMvc.perform(post("/unavailable").requestAttr(CorrelationIds.REQUEST_ATTRIBUTE, CORRELATION_ID))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().exists("Allow"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
                .andExpect(jsonPath("$.title").value(ProblemFactory.titleOf(ErrorCode.METHOD_NOT_ALLOWED)))
                .andExpect(jsonPath("$.correlationId").value(CORRELATION_ID))
                .andExpect(jsonPath("$.instance").value("/unavailable"))
                .andExpect(jsonPath("$.detail").doesNotExist());
    }

    @RestController
    static class ProbeController {

        @GetMapping("/unavailable")
        String unavailable() {
            throw new ServiceUnavailableException(new IllegalStateException(LEAK));
        }
    }
}
