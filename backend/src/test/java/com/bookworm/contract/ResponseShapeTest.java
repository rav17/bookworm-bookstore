package com.bookworm.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.atlassian.oai.validator.report.MessageResolver;
import com.atlassian.oai.validator.schema.SchemaValidator;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.contract.model.Problem;
import com.bookworm.platform.error.ServiceUnavailableException;
import com.bookworm.support.WebSliceSettings;
import com.jayway.jsonpath.JsonPath;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

/**
 * Spike S-4 (FR-009): the JSON the real advice produces, through the application's own Jackson
 * configuration, must match the contract's {@code Problem} schema. If it does not, the advice is
 * fixed, never the contract. The security chain is left out: this test is about the body only.
 */
@WebSliceSettings
@WebMvcTest(controllers = ResponseShapeTest.ProbeController.class)
@Import({ResponseShapeTest.ProbeController.class, ResponseShapeTest.NoGeneratedUserConfiguration.class})
@AutoConfigureMockMvc(addFilters = false)
class ResponseShapeTest {

    private static final String CORRELATION_ID = "req-12345678";

    private static Schema<?> problemSchema;
    private static SchemaValidator schemaValidator;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @BeforeAll
    static void loadProblemSchemaFromTheRealContract() {
        ParseOptions options = new ParseOptions();
        options.setResolve(true);
        // A file URI keeps the path valid when it contains spaces.
        String location = Path.of("..", "api", "openapi.yaml").toAbsolutePath().normalize().toUri().toString();
        OpenAPI contract = new OpenAPIV3Parser().readLocation(location, null, options).getOpenAPI();
        problemSchema = contract.getComponents().getSchemas().get("Problem");
        schemaValidator = new SchemaValidator(contract, new MessageResolver());
    }

    static Stream<Arguments> codesFromTheRealAdvice() {
        return Stream.of(
                Arguments.of("VALIDATION_FAILED", 400,
                        post("/probe/validated").contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"\"}")),
                Arguments.of("NOT_FOUND", 404, get("/probe/missing")),
                Arguments.of("METHOD_NOT_ALLOWED", 405, post("/probe/unavailable")),
                Arguments.of("SERVICE_UNAVAILABLE", 503, get("/probe/unavailable")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("codesFromTheRealAdvice")
    @DisplayName("the advice output matches the Problem schema, with code and correlationId as top-level members")
    void adviceOutputMatchesTheSchema(String code, int status, RequestBuilder request) throws Exception {
        String body = mockMvc.perform(request)
                .andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(problemsIn(body)).as("problems in %s", body).isEmpty();

        Map<String, Object> json = JsonPath.parse(body).read("$");
        assertThat(json).containsEntry("code", code).containsEntry("status", status).doesNotContainKey("properties");
        assertThat(json.get("correlationId")).isInstanceOf(String.class);

        // The generated model and the Spring ProblemDetail JSON agree on every field name and value.
        Problem generated = jsonMapper.readValue(body, Problem.class);
        assertThat(generated.getCode()).isEqualTo(ErrorCode.valueOf(code));
        assertThat(generated.getStatus()).isEqualTo(status);
        assertThat(generated.getType()).isEqualTo("about:blank");
        assertThat(generated.getCorrelationId()).isEqualTo(json.get("correlationId"));
    }

    @Test
    @DisplayName("fault control: members nested under \"properties\" are reported by the same check")
    void nestedMembersAreReported() {
        String nested = """
                {"type":"about:blank","title":"Resource not found","status":404,
                 "properties":{"code":"NOT_FOUND","correlationId":"%s"}}""".formatted(CORRELATION_ID);

        assertThat(problemsIn(nested))
                .anyMatch(p -> p.contains("nested under \"properties\""))
                .anyMatch(p -> p.contains("member not in the Problem schema: properties"))
                .anyMatch(p -> p.startsWith("schema:"));
    }

    @Test
    @DisplayName("fault control: a code outside the contract's enum is reported")
    void unknownCodeIsReported() {
        String body = """
                {"type":"about:blank","title":"Resource not found","status":404,
                 "code":"NOT_A_CODE","correlationId":"%s"}""".formatted(CORRELATION_ID);

        assertThat(problemsIn(body)).isNotEmpty().allMatch(p -> p.startsWith("schema:"));
    }

    @Test
    @DisplayName("fault control: a correlation id outside the contract's pattern is reported")
    void badCorrelationIdIsReported() {
        String body = """
                {"type":"about:blank","title":"Resource not found","status":404,
                 "code":"NOT_FOUND","correlationId":"x"}""";

        assertThat(problemsIn(body)).isNotEmpty().allMatch(p -> p.startsWith("schema:"));
    }

    @Test
    @DisplayName("fault control: a body that already conforms has no problems")
    void conformingBodyHasNoProblems() {
        String body = """
                {"type":"about:blank","title":"Resource not found","status":404,
                 "code":"NOT_FOUND","correlationId":"%s"}""".formatted(CORRELATION_ID);

        assertThat(problemsIn(body)).isEmpty();
    }

    /** One check for real responses and fault bodies alike, so the faults exercise the assertions that matter. */
    private static List<String> problemsIn(String body) {
        List<String> problems = new ArrayList<>();
        Map<String, Object> json = JsonPath.parse(body).read("$");
        if (json.containsKey("properties")) {
            problems.add("members are nested under \"properties\"");
        }
        Set<String> declared = problemSchema.getProperties().keySet();
        json.keySet().stream()
                .filter(member -> !declared.contains(member))
                .forEach(member -> problems.add("member not in the Problem schema: " + member));
        schemaValidator.validate(body, problemSchema, "body").getMessages()
                .forEach(message -> problems.add("schema: " + message.getMessage()));
        return problems;
    }

    @RestController
    static class ProbeController {

        record Payload(@NotBlank String title) {}

        @GetMapping("/probe/unavailable")
        String unavailable() {
            throw new ServiceUnavailableException();
        }

        @PostMapping("/probe/validated")
        String validated(@Valid @RequestBody Payload payload) {
            return payload.title();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class NoGeneratedUserConfiguration {

        @Bean
        UserDetailsService noUsers() {
            return username -> {
                throw new UsernameNotFoundException("No test users exist");
            };
        }
    }
}
