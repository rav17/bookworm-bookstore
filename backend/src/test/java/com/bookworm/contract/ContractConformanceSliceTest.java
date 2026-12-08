package com.bookworm.contract;

import static com.atlassian.oai.validator.mockmvc.OpenApiValidationMatchers.openApi;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.atlassian.oai.validator.model.SimpleRequest;
import com.atlassian.oai.validator.model.SimpleResponse;
import com.atlassian.oai.validator.report.ValidationReport;
import com.bookworm.contract.ContractDrift.Endpoint;
import com.bookworm.platform.correlation.CorrelationIdConfig;
import com.bookworm.platform.error.ServiceUnavailableException;
import com.bookworm.platform.health.HealthController;
import com.bookworm.platform.health.HealthService;
import com.bookworm.platform.security.SecurityConfig;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.WebSliceSettings;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The structural and behavioural layers of the contract check (FR-009, FR-012, SC-005), run over the
 * web slice with a stubbed health service so that no database is needed. It sees only the controllers
 * named below. Full contract-to-handler drift is asserted by ContractConformanceTest, which loads
 * the complete application once the feature controllers are implemented.
 */
@WebSliceSettings
@WebMvcTest(controllers = HealthController.class)
@Import({SecurityConfig.class, CorrelationIdConfig.class})
class ContractConformanceSliceTest {

    private static final Path CONTRACT = Path.of("..", "api", "openapi.yaml");
    private static final String HEALTH = "/api/v1/health";

    private static OpenApiInteractionValidator validator;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HealthService healthService;

    @BeforeAll
    static void loadContract() {
        validator = OpenApiInteractionValidator.createForSpecificationUrl(
                        CONTRACT.toAbsolutePath().normalize().toUri().toString())
                .build();
    }

    @Test
    @DisplayName("behavioural: the real 200 answer to the health probe is valid against the contract")
    void healthyAnswerIsValid() throws Exception {
        mockMvc.perform(get(HEALTH)).andExpect(status().isOk()).andExpect(openApi().isValid(validator));
    }

    @Test
    @DisplayName("behavioural: the real 503 answer to the health probe is valid against the contract")
    void unavailableAnswerIsValid() throws Exception {
        doThrow(new ServiceUnavailableException()).when(healthService).requireReady();

        mockMvc.perform(get(HEALTH))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
                .andExpect(openApi().isValid(validator));
    }

    @Test
    @DisplayName("control: the validator accepts a good pair, so the rejections below are for their own reason")
    void validatorAcceptsAGoodPair() {
        ValidationReport report = validator.validate(
                SimpleRequest.Builder.get(HEALTH).build(),
                SimpleResponse.Builder.ok()
                        .withContentType("application/json")
                        .withBody("{\"status\":\"UP\"}")
                        .build());

        assertThat(report.hasErrors()).as(report.getMessages().toString()).isFalse();
    }

    @Test
    @DisplayName("control: a status the operation does not declare is rejected")
    void validatorRejectsAnUndeclaredStatus() {
        ValidationReport report = validator.validate(
                SimpleRequest.Builder.get(HEALTH).build(),
                SimpleResponse.Builder.notFound().withContentType("application/json").withBody("{}").build());

        assertThat(report.hasErrors()).isTrue();
        assertThat(report.getMessages()).extracting(ValidationReport.Message::getKey)
                .anyMatch(key -> key.startsWith("validation.response.status"));
    }

    @Test
    @DisplayName("control: a body outside the schema is rejected")
    void validatorRejectsABodyOutsideTheSchema() {
        ValidationReport report = validator.validate(
                SimpleRequest.Builder.get(HEALTH).build(),
                SimpleResponse.Builder.ok()
                        .withContentType("application/json")
                        .withBody("{\"status\":\"DOWN\"}")
                        .build());

        assertThat(report.hasErrors()).isTrue();
        assertThat(report.getMessages()).extracting(ValidationReport.Message::getKey)
                .anyMatch(key -> key.startsWith("validation.response.body"));
    }

    @Test
    @DisplayName("control: a path the contract does not document is rejected")
    void validatorRejectsAnUndocumentedPath() {
        ValidationReport report = validator.validate(
                SimpleRequest.Builder.get("/api/v1/nothing").build(),
                SimpleResponse.Builder.ok().build());

        assertThat(report.hasErrors()).isTrue();
        assertThat(report.getMessages()).extracting(ValidationReport.Message::getKey)
                .anyMatch(key -> key.startsWith("validation.request.path"));
    }

    @Test
    @DisplayName("sweep: the public operations are exactly the approved guest-access allowlist")
    void publicOperationsAreExactlyTheAllowlist() {
        assertThat(ContractDrift.publicOperations(CONTRACT))
                .containsExactlyInAnyOrder(
                        new Endpoint("GET", HEALTH),
                        new Endpoint("GET", "/api/v1/categories"),
                        new Endpoint("GET", "/api/v1/publishers"),
                        new Endpoint("GET", "/api/v1/books"),
                        new Endpoint("GET", "/api/v1/books/{}"),
                        new Endpoint("GET", "/api/v1/books/{}/reviews"),
                        new Endpoint("GET", "/api/v1/books/{}/related"),
                        new Endpoint("GET", "/api/v1/home"),
                        new Endpoint("GET", "/api/v1/csrf"),
                        new Endpoint("POST", "/api/v1/members"),
                        new Endpoint("POST", "/api/v1/auth/session"),
                        new Endpoint("GET", "/api/v1/cart"),
                        new Endpoint("PUT", "/api/v1/cart/items/{}"),
                        new Endpoint("DELETE", "/api/v1/cart/items/{}"));
    }

    @Test
    @DisplayName("sweep: every operation the contract calls public is reachable without credentials")
    void publicOperationsAreReachableAnonymously() throws Exception {
        for (Endpoint operation : ContractDrift.publicOperations(CONTRACT)) {
            int status = mockMvc.perform(
                            request(HttpMethod.valueOf(operation.method()), concrete(operation)).with(CsrfCookie.valid()))
                    .andReturn()
                    .getResponse()
                    .getStatus();

            assertThat(status).as(operation.toString()).isNotIn(401, 403);
        }
    }

    // The companion public-operation test pins the current contract; T057 proves denial with protected fixtures.
    @Test
    @DisplayName("sweep: every other documented operation answers an anonymous caller with 401 AUTHENTICATION_REQUIRED")
    void protectedOperationsRejectAnonymousCallers() throws Exception {
        Set<Endpoint> protectedOperations = new TreeSet<>(ContractDrift.documented(CONTRACT));
        protectedOperations.removeAll(ContractDrift.publicOperations(CONTRACT));

        for (Endpoint operation : protectedOperations) {
            mockMvc.perform(request(HttpMethod.valueOf(operation.method()), concrete(operation)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
        }
    }

    private static String concrete(Endpoint operation) {
        return operation.path().replace("{}", "1");
    }
}
