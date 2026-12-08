package com.bookworm.contract;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.parameters.Parameter;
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
    @DisplayName("optional-session catalogue and review reads allow both a session and anonymous access")
    void optionalSessionReadsDeclareBothSecurityAlternatives() {
        OpenAPI api = readContract(CONTRACT);

        for (String path : List.of(
                "/api/v1/books",
                "/api/v1/books/{bookId}",
                "/api/v1/books/{bookId}/reviews",
                "/api/v1/books/{bookId}/related",
                "/api/v1/home")) {
            Operation operation = api.getPaths().get(path).getGet();
            assertThat(operation.getSecurity()).as(path).hasSize(2);
            assertThat(operation.getSecurity()).as(path).anySatisfy(requirement ->
                    assertThat(requirement).containsKey("sessionCookie"));
            assertThat(operation.getSecurity()).as(path).anySatisfy(requirement ->
                    assertThat(requirement).isEmpty());
        }
    }

    @Test
    @DisplayName("orders operations declare member security, idempotency, bounded history, and stable errors")
    void ordersContractIsComplete() {
        OpenAPI api = readContract(CONTRACT);

        assertThat(api.getPaths()).containsKeys(
                "/api/v1/checkout/quote",
                "/api/v1/orders",
                "/api/v1/orders/{orderId}",
                "/api/v1/orders/{orderId}/buy-again");

        Operation quote = api.getPaths().get("/api/v1/checkout/quote").getGet();
        assertThat(quote.getSecurity()).isNotEmpty();
        assertThat(quote.getParameters())
                .anySatisfy(parameter -> assertThat(parameter.getName()).isEqualTo("addressId"));
        assertThat(quote.getResponses()).containsKey("200");

        PathItem orders = api.getPaths().get("/api/v1/orders");
        Operation place = orders.getPost();
        assertThat(place.getDescription()).contains("CSRF cookie/header");
        Parameter idempotencyKey = place.getParameters().stream()
                .filter(parameter -> "Idempotency-Key".equals(parameter.getName()))
                .findFirst()
                .orElseThrow();
        assertThat(idempotencyKey.getRequired()).isTrue();
        assertThat(idempotencyKey.getSchema().getPattern())
                .startsWith("^\"")
                .contains("[0-9a-fA-F]{8}")
                .endsWith("\"$");
        assertThat(place.getResponses()).containsKeys("201", "422");
        assertThat(orders.getGet().getParameters())
                .filteredOn(parameter -> "size".equals(parameter.getName()))
                .singleElement()
                .satisfies(parameter -> assertThat(parameter.getSchema().getMaximum()).isEqualByComparingTo("100"));

        Operation buyAgain = api.getPaths().get("/api/v1/orders/{orderId}/buy-again").getPost();
        assertThat(buyAgain.getResponses()).containsKeys("200", "409", "422");
        assertThat(api.getComponents().getSchemas().get("ErrorCode").getEnum())
                .contains("IDEMPOTENCY_KEY_REUSED", "BUY_AGAIN_UNAVAILABLE");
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
        SwaggerParseResult parsed = parse(contract);

        List<String> problems = new ArrayList<>();
        if (parsed.getMessages() != null) {
            parsed.getMessages().forEach(message -> problems.add("parser: " + message));
        }
        OpenAPI api = parsed.getOpenAPI();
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

    private static OpenAPI readContract(Path contract) {
        return parse(contract).getOpenAPI();
    }

    private static SwaggerParseResult parse(Path contract) {
        ParseOptions options = new ParseOptions();
        options.setResolve(true);
        // A file URI keeps the path valid when it contains spaces.
        return new OpenAPIV3Parser().readLocation(contract.toUri().toString(), null, options);
    }

    // An empty list (security: []) is a deliberate "public" declaration; only an absent entry is a gap.
    private static boolean declaresOrInheritsSecurity(OpenAPI api, Operation operation) {
        return operation.getSecurity() != null || api.getSecurity() != null;
    }
}
