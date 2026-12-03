package com.bookworm.contract;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import io.swagger.v3.parser.core.models.SwaggerParseResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The contract is the source of truth, so a build with an invalid contract must fail (FR-009). */
class ContractValidityTest {

    private static final Path CONTRACT = Path.of("..", "api", "openapi.yaml");

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("the contract parses with every reference resolved and meets the structural rules")
    void contractIsValid() {
        assertThat(problemsIn(CONTRACT)).as("problems found in api/openapi.yaml").isEmpty();
    }

    @Test
    @DisplayName("a broken $ref is reported, so a bad reference cannot pass unnoticed")
    void brokenReferenceIsReported() throws IOException {
        Path broken = variant(text -> text.replace("#/components/schemas/HealthStatus", "#/components/schemas/Nope"));

        assertThat(problemsIn(broken)).anyMatch(problem -> problem.contains("Nope"));
    }

    @Test
    @DisplayName("an operation with no security entry, declared or inherited, is reported")
    void operationWithoutSecurityIsReported() throws IOException {
        Path open = variant(text -> text.replaceFirst("(?m)^\\s*security: \\[]\\R", ""));

        assertThat(problemsIn(open))
                .anyMatch(problem -> problem.contains("GET /api/v1/health") && problem.contains("security"));
    }

    @Test
    @DisplayName("a security requirement inherited from the top level counts as declared")
    void inheritedSecurityIsAccepted() throws IOException {
        Path inherited = variant(text -> text.replaceFirst("(?m)^\\s*security: \\[]\\R", "")
                .replaceFirst("(?m)^components:\\R", "components:\n"
                        + "  securitySchemes:\n"
                        + "    sessionCookie:\n"
                        + "      type: apiKey\n"
                        + "      in: cookie\n"
                        + "      name: JSESSIONID\n")
                .replaceFirst("(?m)^paths:", "security:\n  - sessionCookie: []\npaths:"));

        assertThat(problemsIn(inherited)).isEmpty();
    }

    @Test
    @DisplayName("a missing info.version is reported")
    void missingVersionIsReported() throws IOException {
        Path unversioned = variant(text -> text.replaceFirst("(?m)^  version: .*\\R", ""));

        assertThat(problemsIn(unversioned)).anyMatch(problem -> problem.contains("info.version"));
    }

    private Path variant(UnaryOperator<String> change) throws IOException {
        String original = Files.readString(CONTRACT);
        String changed = change.apply(original);
        assertThat(changed).as("the fault must actually change the contract").isNotEqualTo(original);
        Path copy = tempDir.resolve("openapi.yaml");
        Files.writeString(copy, changed);
        return copy;
    }

    /** Every problem the build should refuse; empty means the contract is acceptable. */
    private static List<String> problemsIn(Path contract) {
        ParseOptions options = new ParseOptions();
        options.setResolve(true);
        // A file URI keeps the path valid when it contains spaces.
        SwaggerParseResult result = new OpenAPIV3Parser().readLocation(contract.toUri().toString(), null, options);

        List<String> problems = new ArrayList<>();
        if (result.getMessages() != null) {
            result.getMessages().forEach(message -> problems.add("parser: " + message));
        }
        OpenAPI api = result.getOpenAPI();
        if (api == null) {
            problems.add("the contract could not be parsed at all");
            return problems;
        }
        if (api.getInfo() == null || api.getInfo().getVersion() == null || api.getInfo().getVersion().isBlank()) {
            problems.add("info.version is missing");
        }
        PathItem health = api.getPaths() == null ? null : api.getPaths().get("/api/v1/health");
        if (health == null || health.getGet() == null) {
            problems.add("GET /api/v1/health is not documented");
        }
        if (api.getPaths() != null) {
            for (Map.Entry<String, PathItem> path : api.getPaths().entrySet()) {
                path.getValue().readOperationsMap().forEach((method, operation) -> {
                    if (!declaresOrInheritsSecurity(api, operation)) {
                        problems.add(method + " " + path.getKey() + " declares no security entry and inherits none");
                    }
                });
            }
        }
        return problems;
    }

    // An empty list (security: []) is a deliberate "public" declaration; only an absent entry is a gap.
    private static boolean declaresOrInheritsSecurity(OpenAPI api, Operation operation) {
        return operation.getSecurity() != null || api.getSecurity() != null;
    }
}
