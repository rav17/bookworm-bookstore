package com.bookworm.contract;

import static com.atlassian.oai.validator.mockmvc.OpenApiValidationMatchers.openApi;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.contract.ContractDrift.Endpoint;
import com.bookworm.contract.ContractDrift.Report;
import com.bookworm.support.DatabaseBackedTest;
import com.bookworm.support.CsrfCookie;
import com.atlassian.oai.validator.OpenApiInteractionValidator;
import jakarta.servlet.http.Cookie;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import io.swagger.v3.parser.core.models.SwaggerParseResult;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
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
    private static final String CATALOGUE_CORRELATION_ID = "trace-abc-12345";
    private static final Set<Endpoint> CATALOGUE_OPERATIONS = Set.of(
            new Endpoint("GET", "/api/v1/categories"),
            new Endpoint("GET", "/api/v1/publishers"),
            new Endpoint("GET", "/api/v1/books"),
            new Endpoint("GET", "/api/v1/books/{}"),
            new Endpoint("GET", "/api/v1/books/{}/reviews"),
            new Endpoint("GET", "/api/v1/books/{}/related"),
            new Endpoint("GET", "/api/v1/home"));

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
            MockHttpServletRequestBuilder requestBuilder =
                    request(HttpMethod.valueOf(operation.method()), concrete(operation))
                    .with(CsrfCookie.valid())
                    .with(mockRequest -> {
                        Cookie[] cookies = mockRequest.getCookies();
                        Cookie[] withSession = Arrays.copyOf(cookies, cookies.length + 1);
                        withSession[cookies.length] = new Cookie("JSESSIONID", "contract-test-session");
                        mockRequest.setCookies(withSession);
                        return mockRequest;
                    });
            String body = contractRequestBody(operation);
            if (body != null) {
                requestBuilder.contentType(MediaType.APPLICATION_JSON).content(body);
            }
            if (operation.path().equals("/api/v1/orders")
                    || operation.path().equals("/api/v1/orders/{}/buy-again")
                    || operation.path().equals("/api/v1/orders/{}/payments")
                    || (operation.method().equals("POST")
                            && operation.path().equals("/api/v1/orders/{}/cancellation"))
                    || (operation.method().equals("POST")
                            && operation.path().equals("/api/v1/orders/{}/returns"))
                    || operation.path().startsWith("/api/v1/operations/")) {
                requestBuilder.header("Idempotency-Key", "\"018f0000-0000-7000-8000-000000000001\"");
            }
            mockMvc.perform(requestBuilder).andExpect(openApi().isValid(validator));
        }
    }

    @Test
    @DisplayName("sweep: the public operations are exactly the approved guest-access allowlist")
    void publicOperationsAreExactlyTheApprovedAllowlist() {
        assertThat(ContractDrift.publicOperations(CONTRACT))
                .containsExactlyInAnyOrder(
                        new Endpoint("GET", HEALTH),
                        new Endpoint("GET", "/api/v1/csrf"),
                        new Endpoint("POST", "/api/v1/members"),
                        new Endpoint("POST", "/api/v1/auth/session"),
                        new Endpoint("GET", "/api/v1/categories"),
                        new Endpoint("GET", "/api/v1/publishers"),
                        new Endpoint("GET", "/api/v1/books"),
                        new Endpoint("GET", "/api/v1/books/{}"),
                        new Endpoint("GET", "/api/v1/books/{}/reviews"),
                        new Endpoint("GET", "/api/v1/books/{}/related"),
                        new Endpoint("GET", "/api/v1/home"),
                        new Endpoint("GET", "/api/v1/cart"),
                        new Endpoint("PUT", "/api/v1/cart/items/{}"),
                        new Endpoint("DELETE", "/api/v1/cart/items/{}"));
    }

    @Test
    @DisplayName("sweep: every public operation is reachable without credentials")
    void publicOperationsAreReachableAnonymously() throws Exception {
        for (Endpoint operation : ContractDrift.publicOperations(CONTRACT)) {
            int responseStatus = mockMvc.perform(
                            request(HttpMethod.valueOf(operation.method()), concrete(operation)).with(CsrfCookie.valid()))
                    .andReturn()
                    .getResponse()
                    .getStatus();

            assertThat(responseStatus).as(operation.toString()).isNotIn(401, 403);
        }
    }

    @Test
    @DisplayName("sweep: catalogue responses do not vary between anonymous and member contexts")
    void catalogueContentIsIdenticalForAnonymousAndMemberContexts() throws Exception {
        for (Endpoint operation : CATALOGUE_OPERATIONS) {
            String path = concrete(operation);
            var anonymous = mockMvc.perform(request(HttpMethod.GET, path)
                            .with(CsrfCookie.valid())
                            .header("X-Correlation-Id", CATALOGUE_CORRELATION_ID))
                    .andReturn();
            var member = mockMvc.perform(request(HttpMethod.GET, path)
                            .with(CsrfCookie.valid())
                            .with(user("catalogue-member"))
                            .header("X-Correlation-Id", CATALOGUE_CORRELATION_ID))
                    .andReturn();

            assertThat(member.getResponse().getStatus())
                    .as(operation + " status for member vs anonymous")
                    .isEqualTo(anonymous.getResponse().getStatus());
            assertThat(member.getResponse().getContentAsString())
                    .as(operation + " content for member vs anonymous")
                    .isEqualTo(anonymous.getResponse().getContentAsString());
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

    @Test
    @DisplayName("sweep: address operations are authenticated, closed, CSRF-protected, and correlated")
    void addressContractEnforcesOwnershipBoundaries() {
        OpenAPI contract = parsedContract();
        Map<String, Set<String>> expectedAddressOperations = Map.of(
                "/api/v1/members/me/addresses", Set.of("GET", "POST"),
                "/api/v1/members/me/addresses/{addressId}", Set.of("GET", "PATCH", "DELETE"),
                "/api/v1/members/me/addresses/{addressId}/default", Set.of("PUT"));

        for (Map.Entry<String, Set<String>> path : expectedAddressOperations.entrySet()) {
            for (String method : path.getValue()) {
                Operation operation = operation(contract.getPaths().get(path.getKey()), method);
                assertThat(operation).as(method + " " + path.getKey()).isNotNull();
                assertThat(operation.getSecurity()).as(method + " " + path.getKey()).isNotEmpty();
                if (!method.equals("GET")) {
                    assertThat(operation.getDescription()).containsIgnoringCase("CSRF");
                }
                operation.getResponses().forEach((status, response) -> {
                    ApiResponse resolved = resolveResponse(contract, response);
                    assertThat(resolved.getHeaders())
                            .as(status + " " + method + " " + path.getKey())
                            .containsKey("X-Correlation-Id");
                    if (status.startsWith("4") || status.startsWith("5")) {
                        assertThat(resolved.getContent())
                                .as(status + " " + method + " " + path.getKey())
                                .containsKey("application/problem+json");
                    }
                });
            }
        }

        assertThat(ContractDrift.documented(CONTRACT))
                .contains(
                        new Endpoint("GET", "/api/v1/members/me/addresses"),
                        new Endpoint("POST", "/api/v1/members/me/addresses"),
                        new Endpoint("GET", "/api/v1/members/me/addresses/{addressId}"),
                        new Endpoint("PATCH", "/api/v1/members/me/addresses/{addressId}"),
                        new Endpoint("DELETE", "/api/v1/members/me/addresses/{addressId}"),
                        new Endpoint("PUT", "/api/v1/members/me/addresses/{addressId}/default"));

        assertClosedSchema(contract, "DeliveryAddressInput", Set.of(
                "recipientName", "contactPhone", "addressLine1", "addressLine2",
                "locality", "region", "postalCode", "countryCode", "label"));
        assertClosedSchema(contract, "DeliveryAddressPatch", Set.of(
                "recipientName", "contactPhone", "addressLine1", "addressLine2",
                "locality", "region", "postalCode", "countryCode", "label"));
        assertClosedSchema(contract, "DeliveryAddress", Set.of(
                "id", "recipientName", "contactPhone", "addressLine1", "addressLine2",
                "locality", "region", "postalCode", "countryCode", "label", "isDefault",
                "createdAt", "updatedAt"));

        ApiResponse notFound = contract.getComponents().getResponses().get("NotFound");
        assertThat(notFound.getHeaders()).containsKey("X-Correlation-Id");
        assertThat(notFound.getContent()).containsKey("application/problem+json");
    }

    @Test
    @DisplayName("sweep: payment contract is authenticated, idempotent, token-only, and result-complete")
    void paymentContractIsComplete() {
        OpenAPI contract = parsedContract();
        String path = "/api/v1/orders/{orderId}/payments";
        Operation payment = contract.getPaths().get(path).getPost();

        assertThat(payment.getSecurity()).isNotEmpty();
        assertThat(payment.getDescription())
                .contains("authenticated order owner")
                .contains("CSRF")
                .contains("positive amount")
                .contains("body may be omitted")
                .contains("Never send PAN");
        Parameter key = payment.getParameters().stream()
                .filter(parameter -> "Idempotency-Key".equals(parameter.getName()))
                .findFirst()
                .orElseThrow();
        assertThat(key.getRequired()).isTrue();
        assertThat(payment.getRequestBody().getRequired()).isFalse();
        assertThat(payment.getResponses()).containsKeys("200", "202", "400", "401", "404", "409", "422");

        for (String responseCode : payment.getResponses().keySet()) {
            ApiResponse response = resolveResponse(contract, payment.getResponses().get(responseCode));
            assertThat(response.getHeaders())
                    .as("payment response %s has a correlation header", responseCode)
                    .containsKey("X-Correlation-Id");
            if (responseCode.startsWith("4") || responseCode.startsWith("5")) {
                assertThat(response.getContent())
                        .as("payment response %s uses Problem Details", responseCode)
                        .containsKey("application/problem+json");
            }
        }

        assertClosedSchema(contract, "PaymentRequest", Set.of("method", "token"));
        assertClosedSchema(contract, "PaymentResult",
                Set.of("status", "submissionId", "amount", "currency", "method", "paymentAttemptId", "order"));
        assertThat(contract.getComponents().getSchemas().get("PaymentResult").getRequired())
                .contains("status", "submissionId", "amount", "currency", "order");
        Schema<?> requestSchema = contract.getComponents().getSchemas().get("PaymentRequest");
        Schema<?> resultSchema = contract.getComponents().getSchemas().get("PaymentResult");
        assertThat(requestSchema.getProperties()).containsKeys("method", "token");
        assertThat(((Schema<?>) requestSchema.getProperties().get("method")).getEnum())
                .isEqualTo(java.util.List.of("CREDIT_CARD", "DEBIT_CARD", "UPI", "EXTERNAL_WALLET"));
        assertThat(((Schema<?>) requestSchema.getProperties().get("token")).getMinLength()).isEqualTo(1);
        assertThat(((Schema<?>) requestSchema.getProperties().get("token")).getMaxLength()).isEqualTo(256);
        assertThat(resultSchema.getProperties()).containsKeys(
                "status", "submissionId", "amount", "currency", "method", "paymentAttemptId", "order");
    }

    @Test
    @DisplayName("sweep: F-008 operations preserve anonymous reads, member ownership, shared errors, and bounded schemas")
    void engagementContractIsComplete() {
        OpenAPI contract = parsedContract();
        Map<String, Set<String>> expectedOperations = Map.of(
                "/api/v1/books/{bookId}/reviews", Set.of("GET", "POST"),
                "/api/v1/members/me/recommendations", Set.of("GET"),
                "/api/v1/members/me/wishlist", Set.of("GET"),
                "/api/v1/members/me/wishlist/{bookId}", Set.of("PUT", "DELETE"),
                "/api/v1/members/me/writers", Set.of("GET"),
                "/api/v1/members/me/writers/{writerId}", Set.of("PUT", "DELETE"));

        for (Map.Entry<String, Set<String>> path : expectedOperations.entrySet()) {
            for (String method : path.getValue()) {
                Operation operation = operation(contract.getPaths().get(path.getKey()), method);
                assertThat(operation).as(method + " " + path.getKey()).isNotNull();
                assertThat(operation.getSecurity()).as(method + " " + path.getKey()).isNotEmpty();
                if (method.equals("GET") && path.getKey().equals("/api/v1/books/{bookId}/reviews")) {
                    assertThat(operation.getSecurity()).anySatisfy(requirement ->
                            assertThat(requirement).containsKey("sessionCookie"));
                    assertThat(operation.getSecurity()).anySatisfy(requirement ->
                            assertThat(requirement).isEmpty());
                } else {
                    assertThat(operation.getSecurity()).as(method + " " + path.getKey())
                            .allSatisfy(requirement -> assertThat(requirement).containsKey("sessionCookie"));
                }
                if (!method.equals("GET")) {
                    assertThat(operation.getDescription()).containsIgnoringCase("CSRF");
                }
                operation.getResponses().forEach((status, response) -> {
                    ApiResponse resolved = resolveResponse(contract, response);
                    assertThat(resolved.getHeaders())
                            .as(status + " " + method + " " + path.getKey())
                            .containsKey("X-Correlation-Id");
                    if (status.startsWith("4") || status.startsWith("5")) {
                        assertThat(resolved.getContent())
                                .as(status + " " + method + " " + path.getKey())
                                .containsKey("application/problem+json");
                    }
                });
            }
        }

        assertThat(ContractDrift.documented(CONTRACT))
                .contains(
                        new Endpoint("GET", "/api/v1/books/{bookId}/reviews"),
                        new Endpoint("POST", "/api/v1/books/{bookId}/reviews"),
                        new Endpoint("GET", "/api/v1/members/me/recommendations"),
                        new Endpoint("GET", "/api/v1/members/me/wishlist"),
                        new Endpoint("PUT", "/api/v1/members/me/wishlist/{bookId}"),
                        new Endpoint("DELETE", "/api/v1/members/me/wishlist/{bookId}"),
                        new Endpoint("GET", "/api/v1/members/me/writers"),
                        new Endpoint("PUT", "/api/v1/members/me/writers/{writerId}"),
                        new Endpoint("DELETE", "/api/v1/members/me/writers/{writerId}"));

        assertClosedSchema(contract, "BookReviewWrite", Set.of("rating", "reviewText"));
        assertClosedSchema(contract, "BookReview", Set.of("rating", "reviewText"));
        assertClosedSchema(contract, "RecommendationList", Set.of("items"));
        assertClosedSchema(contract, "WriterSummary", Set.of("id", "name"));
        assertThat(contract.getComponents().getSchemas().get("BookReviewWrite").getRequired()).contains("rating");
        assertThat(contract.getComponents().getSchemas().get("BookReview").getProperties())
                .doesNotContainKeys("memberId", "username", "profile");
        assertThat(((Schema<?>) contract.getComponents().getSchemas()
                        .get("RecommendationList").getProperties().get("items"))
                        .getMaxItems())
                .isEqualTo(100);
        assertThat(contract.getPaths().get("/api/v1/members/me/wishlist").getGet()
                        .getResponses().get("200").getContent().get("application/json").getSchema().get$ref())
                .isEqualTo("#/components/schemas/BookPage");
    }

    private static String concrete(Endpoint operation) {
        String path = operation.path();
        if (path.startsWith("/api/v1/books/")) {
            return path.replace("{}", "40000000-0000-0000-0000-000000000001");
        }
        if (path.startsWith("/api/v1/orders/")) {
            return path.replace("{}", "40000000-0000-0000-0000-000000000001");
        }
        return path.replace("{}", "1");
    }

    private static String contractRequestBody(Endpoint operation) {
        return switch (operation.method() + " " + operation.path()) {
            case "POST /api/v1/members" -> """
                    {"username":"contract%s","password":"Contract-Password-12345"}
                    """.formatted(UUID.randomUUID().toString().replace("-", "").substring(0, 12));
            case "POST /api/v1/auth/session" ->
                "{\"username\":\"missing-contract-member\",\"password\":\"Contract-Password-12345\"}";
            case "PUT /api/v1/cart/items/{}" -> "{\"quantity\":1}";
            case "PUT /api/v1/cart/coupon" -> "{\"code\":\"CONTRACT-COUPON\"}";
            case "PUT /api/v1/cart/points" -> "{\"points\":1}";
            case "POST /api/v1/orders" -> "{\"reviewToken\":\"" + "0".repeat(64) + "\"}";
            case "POST /api/v1/orders/{}/payments" -> "{\"method\":\"CREDIT_CARD\",\"token\":\"contract-token\"}";
            case "POST /api/v1/orders/{}/returns" ->
                "{\"reason\":\"DAMAGED\",\"lines\":[{\"bookFormatId\":\"60000000-0000-0000-0000-000000000001\",\"quantity\":1}]}";
            case "POST /api/v1/books/{}/reviews" -> "{\"rating\":5}";
            case "POST /api/v1/operations/orders/{}/shipment-events" -> "{\"status\":\"SHIPPED\"}";
            case "POST /api/v1/operations/returns/{}/shipment-events" -> "{\"status\":\"IN_TRANSIT\"}";
            case "POST /api/v1/operations/returns/{}/decision" -> "{\"decision\":\"REJECTED\"}";
            case "POST /api/v1/members/me/addresses" -> """
                    {
                      "recipientName": "Contract Recipient",
                      "contactPhone": "+1-555-0100",
                      "addressLine1": "1 Main Street",
                      "locality": "Example City",
                      "region": "Example Region",
                      "postalCode": "A1B 2C3",
                      "countryCode": "US"
                    }
                    """;
            case "PATCH /api/v1/members/me/addresses/{}" -> "{\"locality\":\"Example City\"}";
            default -> null;
        };
    }

    private static OpenAPI parsedContract() {
        ParseOptions options = new ParseOptions();
        options.setResolve(true);
        SwaggerParseResult result =
                new OpenAPIV3Parser().readLocation(CONTRACT.toUri().toString(), null, options);
        if (result.getOpenAPI() == null) {
            throw new IllegalStateException("The contract could not be read: " + result.getMessages());
        }
        return result.getOpenAPI();
    }

    private static Operation operation(PathItem path, String method) {
        return switch (method) {
            case "GET" -> path.getGet();
            case "POST" -> path.getPost();
            case "PUT" -> path.getPut();
            case "PATCH" -> path.getPatch();
            case "DELETE" -> path.getDelete();
            default -> throw new IllegalArgumentException("Unsupported address method: " + method);
        };
    }

    private static ApiResponse resolveResponse(OpenAPI contract, ApiResponse response) {
        if (response.get$ref() == null) {
            return response;
        }
        String componentName = response.get$ref().substring(response.get$ref().lastIndexOf('/') + 1);
        ApiResponse resolved = contract.getComponents().getResponses().get(componentName);
        if (resolved == null) {
            throw new IllegalStateException("Unresolved response reference: " + response.get$ref());
        }
        return resolved;
    }

    private static void assertClosedSchema(OpenAPI contract, String name, Set<String> writableProperties) {
        var schema = contract.getComponents().getSchemas().get(name);
        assertThat(schema.getAdditionalProperties()).as(name + " must reject unknown properties").isEqualTo(false);
        assertThat(schema.getProperties().keySet()).containsExactlyInAnyOrderElementsOf(writableProperties);
    }
}
