package com.bookworm.platform.security;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.correlation.CorrelationIdConfig;
import com.bookworm.support.WebSliceSettings;
import com.bookworm.support.fixtures.FixtureController;
import com.bookworm.support.fixtures.FixtureSecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@WebSliceSettings
@WebMvcTest(FixtureController.class)
@Import({SecurityConfig.class, FixtureSecurityConfig.class, FixtureController.class, CorrelationIdConfig.class})
class CorsTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("with no configured origins, a cross-origin request is an ACCESS_DENIED problem")
    void crossOriginGetIsRejectedWhenNoOriginIsConfigured() throws Exception {
        var result = mockMvc.perform(get("/fixture/protected").header("Origin", "https://shop.example.com"))
                .andExpect(problem(ErrorCode.ACCESS_DENIED))
                .andReturn();

        assertThat(result.getResponse().getHeader("Access-Control-Allow-Origin")).isNull();
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("with no configured origins, a cross-origin preflight is an ACCESS_DENIED problem")
    void preflightIsRejectedWhenNoOriginIsConfigured() throws Exception {
        var result = mockMvc.perform(options("/fixture/protected")
                        .header("Origin", "https://shop.example.com")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(problem(ErrorCode.ACCESS_DENIED))
                .andReturn();

        assertThat(result.getResponse().getHeader("Access-Control-Allow-Origin")).isNull();
    }
}
