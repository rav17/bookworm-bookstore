package com.bookworm.contract;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.contract.ContractDrift.Endpoint;
import com.bookworm.contract.ContractDrift.Report;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;

/** Proves the comparison itself, so a drift check that always passes cannot go unnoticed (FR-009, SC-005). */
class ContractDriftHelperTest {

    private static final String CONTRACT = """
            openapi: 3.0.3
            info:
              title: Drift fixture
              version: 1.0.0
            paths:
              /api/v1/health:
                get:
                  security: []
                  responses:
                    '200':
                      description: ok
              /api/v1/books/{id}:
                get:
                  security: []
                  responses:
                    '200':
                      description: ok
            """;

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("a documented operation with no handler is reported as documented but not implemented")
    void documentedButNotImplemented() throws IOException {
        Set<Endpoint> documented = ContractDrift.documented(contract());
        Set<Endpoint> implemented = ContractDrift.implemented(List.of(mapping(RequestMethod.GET, "/api/v1/health")));

        Report report = ContractDrift.compare(documented, implemented);

        assertThat(report.documentedButNotImplemented()).containsExactly(new Endpoint("GET", "/api/v1/books/{id}"));
        assertThat(report.implementedButNotDocumented()).isEmpty();
        assertThat(report.describe())
                .contains("documented but not implemented: GET /api/v1/books/{}")
                .doesNotContain("implemented but not documented");
    }

    @Test
    @DisplayName("a handler with no documented operation is reported as implemented but not documented")
    void implementedButNotDocumented() throws IOException {
        Set<Endpoint> documented = ContractDrift.documented(contract());
        Set<Endpoint> implemented = ContractDrift.implemented(List.of(
                mapping(RequestMethod.GET, "/api/v1/health"),
                mapping(RequestMethod.GET, "/api/v1/books/{id}"),
                mapping(RequestMethod.POST, "/api/v1/orders")));

        Report report = ContractDrift.compare(documented, implemented);

        assertThat(report.implementedButNotDocumented()).containsExactly(new Endpoint("POST", "/api/v1/orders"));
        assertThat(report.documentedButNotImplemented()).isEmpty();
        assertThat(report.describe())
                .contains("implemented but not documented: POST /api/v1/orders")
                .doesNotContain("documented but not implemented");
    }

    @Test
    @DisplayName("equal sets report nothing, whatever the path variable is called")
    void equalSetsReportNothing() throws IOException {
        Set<Endpoint> documented = ContractDrift.documented(contract());
        Set<Endpoint> implemented = ContractDrift.implemented(List.of(
                mapping(RequestMethod.GET, "/api/v1/health"), mapping(RequestMethod.GET, "/api/v1/books/{bookId}")));

        Report report = ContractDrift.compare(documented, implemented);

        assertThat(report.isEmpty()).isTrue();
        assertThat(report.describe()).isEmpty();
    }

    @Test
    @DisplayName("the same path with a different method is drift in both directions")
    void methodsAreDistinguished() throws IOException {
        Set<Endpoint> documented = ContractDrift.documented(contract());
        Set<Endpoint> implemented = ContractDrift.implemented(List.of(
                mapping(RequestMethod.POST, "/api/v1/health"), mapping(RequestMethod.GET, "/api/v1/books/{id}")));

        Report report = ContractDrift.compare(documented, implemented);

        assertThat(report.documentedButNotImplemented()).containsExactly(new Endpoint("GET", "/api/v1/health"));
        assertThat(report.implementedButNotDocumented()).containsExactly(new Endpoint("POST", "/api/v1/health"));
    }

    @Test
    @DisplayName("a mapping that accepts every method is not hidden behind a documented operation")
    void anyMethodMappingIsReported() throws IOException {
        Set<Endpoint> documented = ContractDrift.documented(contract());
        RequestMappingInfo anyMethod = RequestMappingInfo.paths("/api/v1/health").build();
        Set<Endpoint> implemented = ContractDrift.implemented(List.of(anyMethod, mapping(RequestMethod.GET, "/api/v1/books/{id}")));

        Report report = ContractDrift.compare(documented, implemented);

        assertThat(report.implementedButNotDocumented()).containsExactly(new Endpoint("ANY", "/api/v1/health"));
        assertThat(report.documentedButNotImplemented()).containsExactly(new Endpoint("GET", "/api/v1/health"));
    }

    @Test
    @DisplayName("only mappings under /api/ are compared, so framework endpoints are not drift")
    void onlyTheApiAreaIsCompared() {
        Set<Endpoint> implemented = ContractDrift.implemented(List.of(
                mapping(RequestMethod.GET, "/error"),
                mapping(RequestMethod.GET, "/docs/index.html"),
                mapping(RequestMethod.GET, "/api"),
                mapping(RequestMethod.GET, "/api/v1/health")));

        assertThat(implemented).containsExactly(new Endpoint("GET", "/api/v1/health"));
    }

    @Test
    @DisplayName("empty security lists and empty alternatives are public; secured or unmarked operations are not")
    void publicOperationsAreTheOnesDeclaringNoSecurity() throws IOException {
        Path mixed = Files.writeString(tempDir.resolve("mixed.yaml"), """
                openapi: 3.0.3
                info:
                  title: Public fixture
                  version: 1.0.0
                components:
                  securitySchemes:
                    sessionCookie:
                      type: apiKey
                      in: cookie
                      name: JSESSIONID
                paths:
                  /api/v1/health:
                    get:
                      security: []
                      responses:
                        '200':
                          description: ok
                  /api/v1/orders:
                    get:
                      security:
                        - sessionCookie: []
                      responses:
                        '200':
                          description: ok
                  /api/v1/books:
                    get:
                      security:
                        - sessionCookie: []
                        - {}
                      responses:
                        '200':
                          description: ok
                  /api/v1/unmarked:
                    get:
                      responses:
                        '200':
                          description: ok
                """);

        assertThat(ContractDrift.publicOperations(mixed))
                .containsExactlyInAnyOrder(
                        new Endpoint("GET", "/api/v1/health"),
                        new Endpoint("GET", "/api/v1/books"));
    }

    private Path contract() throws IOException {
        return Files.writeString(tempDir.resolve("openapi.yaml"), CONTRACT);
    }

    private static RequestMappingInfo mapping(RequestMethod method, String path) {
        return RequestMappingInfo.paths(path).methods(method).build();
    }
}
