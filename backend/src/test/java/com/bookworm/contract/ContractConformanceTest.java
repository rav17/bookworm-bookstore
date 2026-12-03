package com.bookworm.contract;

import static com.atlassian.oai.validator.mockmvc.OpenApiValidationMatchers.openApi;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.contract.ContractDrift.Endpoint;
import com.bookworm.contract.ContractDrift.Report;
import com.bookworm.support.DatabaseBackedTest;
import com.atlassian.oai.validator.OpenApiInteractionValidator;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password"
        })
@AutoConfigureMockMvc
class ContractConformanceTest extends DatabaseBackedTest {

    private static final Path CONTRACT = Path.of("..", "api", "openapi.yaml");
    private static final String HEALTH = "/api/v1/health";

    private static OpenApiInteractionValidator validator;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RequestMappingHandlerMapping requestMappingHandlerMapping;

    @BeforeAll
    static void loadContract() {
        validator = OpenApiInteractionValidator.createForSpecificationUrl(
                        CONTRACT.toAbsolutePath().normalize().toUri().toString())
                .build();
    }

    @Test
    @DisplayName("structural: the full application's API handlers match the contract in both directions")
    void handlersAndContractAgree() {
        Report report = ContractDrift.compare(
                ContractDrift.documented(CONTRACT), ContractDrift.implemented(requestMappingHandlerMapping));

        assertThat(report.isEmpty()).as(report.describe()).isTrue();
    }

    @Test
    @DisplayName("behavioural: each contracted operation accepts the real application's response")
    void everyContractedOperationConforms() throws Exception {
        for (Endpoint operation : ContractDrift.documented(CONTRACT)) {
            mockMvc.perform(request(HttpMethod.valueOf(operation.method()), concrete(operation)))
                    .andExpect(openApi().isValid(validator));
        }
    }

    @Test
    @DisplayName("sweep: the public operations are exactly the health probe")
    void publicOperationsAreExactlyTheHealthProbe() {
        assertThat(ContractDrift.publicOperations(CONTRACT)).containsExactly(new Endpoint("GET", HEALTH));
    }

    @Test
    @DisplayName("sweep: every public operation is reachable without credentials")
    void publicOperationsAreReachableAnonymously() throws Exception {
        for (Endpoint operation : ContractDrift.publicOperations(CONTRACT)) {
            int responseStatus = mockMvc.perform(request(HttpMethod.valueOf(operation.method()), concrete(operation)))
                    .andReturn()
                    .getResponse()
                    .getStatus();

            assertThat(responseStatus).as(operation.toString()).isNotIn(401, 403);
        }
    }

    @Test
    @DisplayName("sweep: every protected operation rejects an anonymous caller with 401 AUTHENTICATION_REQUIRED")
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
