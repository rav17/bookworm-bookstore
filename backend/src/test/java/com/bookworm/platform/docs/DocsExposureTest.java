package com.bookworm.platform.docs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.security.SecurityConfig;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.WebSliceSettings;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The human-readable contract (Swagger UI plus the contract file) exists only under the {@code local}
 * profile. This test boots the same slice twice, with and without that profile, and pins both halves:
 * what is served and under which policy, and that nothing of it exists otherwise.
 */
@WebSliceSettings
@WebMvcTest(controllers = DocsExposureTest.ProbeController.class)
@Import({SecurityConfig.class, DocsExposureTest.ProbeController.class})
class DocsExposureTest {

    private static final Path CONTRACT = Path.of("..", "api", "openapi.yaml");

    private static final String DOCS_POLICY = "default-src 'none'; script-src 'self'; style-src 'self'; "
            + "style-src-elem 'self' 'sha256-RL3ie0nH+Lzz2YNqQN83mnU0J1ot4QL7b99vMdIX99w='; "
            + "img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'";

    private static final Pattern ASSET_REFERENCE = Pattern.compile("(?:src|href)\\s*=\\s*\"([^\"]+)\"");

    private static final Pattern INLINE_SCRIPT = Pattern.compile("(?is)<script(?![^>]*\\ssrc\\s*=)[^>]*>");

    @RestController
    static class ProbeController {

        @GetMapping("/api/v1/other")
        String other() {
            return "other";
        }
    }

    // The exact 401 problem: anything else would mean the request got past security (404) or was turned away
    // in some other shape. The correlation id is not checked here; SecurityDenyByDefaultTest pins the full body.
    private static ResultMatcher deniedBySecurity() {
        return result -> {
            status().isUnauthorized().match(result);
            content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON).match(result);
            jsonPath("$.code").value(ErrorCode.AUTHENTICATION_REQUIRED.getValue()).match(result);
        };
    }

    private static String bodyOf(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static String mediaTypeOf(MvcResult result) {
        MediaType type = MediaType.parseMediaType(result.getResponse().getContentType());
        return type.getType() + "/" + type.getSubtype();
    }

    @Test
    @DisplayName("the inline-script check used below does find an inline script, and ignores a linked one")
    void inlineScriptCheckIsNotVacuous() {
        assertThat(INLINE_SCRIPT.matcher("<script>alert(1)</script>").find()).isTrue();
        assertThat(INLINE_SCRIPT.matcher("<script src=\"./a.js\" charset=\"UTF-8\"> </script>").find())
                .isFalse();
    }

    @Nested
    @ActiveProfiles("local")
    class WithLocalProfile {

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private ApplicationContext context;

        @Test
        @DisplayName("the contract file is served unchanged, without credentials")
        void contractIsServedUnchanged() throws Exception {
            MvcResult result = mockMvc.perform(get("/docs/openapi.yaml"))
                    .andExpect(status().isOk())
                    .andReturn();

            assertThat(bodyOf(result)).isEqualTo(Files.readString(CONTRACT));
        }

        @Test
        @DisplayName("the Swagger UI page is served and carries no inline script")
        void pageIsServedWithoutInlineScript() throws Exception {
            MvcResult result = mockMvc.perform(get("/docs/index.html"))
                    .andExpect(status().isOk())
                    .andReturn();

            assertThat(mediaTypeOf(result)).isEqualTo("text/html");
            assertThat(bodyOf(result)).contains("id=\"swagger-ui\"");
            assertThat(INLINE_SCRIPT.matcher(bodyOf(result)).find())
                    .as("inline script in index.html")
                    .isFalse();
        }

        @Test
        @DisplayName("every asset the page names is served from this application, none from elsewhere")
        void everyNamedAssetIsServed() throws Exception {
            String page = bodyOf(mockMvc.perform(get("/docs/index.html")).andReturn());

            List<String> assets = new ArrayList<>();
            Matcher references = ASSET_REFERENCE.matcher(page);
            while (references.find()) {
                assets.add(references.group(1));
            }

            // At least the stylesheet, the bundle, the preset and the initializer.
            assertThat(assets).hasSizeGreaterThanOrEqualTo(4);
            assertThat(assets).noneMatch(asset -> asset.startsWith("http") || asset.startsWith("//"));
            for (String asset : assets) {
                URI resolved = URI.create("/docs/index.html").resolve(asset);
                mockMvc.perform(get(resolved)).andExpect(status().isOk());
            }
        }

        @ParameterizedTest
        @ValueSource(strings = {"/docs/swagger-initializer.js", "/docs/swagger-ui-bundle.js"})
        @DisplayName("scripts carry a script media type, because nosniff makes a browser refuse anything else")
        void scriptsCarryAScriptMediaType(String path) throws Exception {
            MvcResult result =
                    mockMvc.perform(get(path)).andExpect(status().isOk()).andReturn();

            assertThat(mediaTypeOf(result)).isIn("text/javascript", "application/javascript");
        }

        @Test
        @DisplayName("the stylesheet carries the CSS media type")
        void stylesheetCarriesCssMediaType() throws Exception {
            MvcResult result = mockMvc.perform(get("/docs/swagger-ui.css"))
                    .andExpect(status().isOk())
                    .andReturn();

            assertThat(mediaTypeOf(result)).isEqualTo("text/css");
        }

        @Test
        @DisplayName("the initializer points at the local contract, not at the sample spec")
        void initializerPointsAtTheLocalContract() throws Exception {
            String script = bodyOf(mockMvc.perform(get("/docs/swagger-initializer.js"))
                    .andExpect(status().isOk())
                    .andReturn());

            assertThat(script).containsPattern("url:\\s*[\"']/docs/openapi\\.yaml[\"']");
            assertThat(script).doesNotContainIgnoringCase("petstore").doesNotContain("http://", "https://");
        }

        @ParameterizedTest
        @ValueSource(strings = {"/docs/index.html", "/docs/openapi.yaml", "/docs/swagger-initializer.js"})
        @DisplayName("docs responses carry the relaxed policy, with no inline allowance for script or style")
        void docsResponsesCarryTheRelaxedPolicy(String path) throws Exception {
            mockMvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Security-Policy", DOCS_POLICY));
        }

        @ParameterizedTest
        @ValueSource(strings = {"/api/v1/other", "/docsx/openapi.yaml", "/documents/openapi.yaml", "/nope"})
        @DisplayName("the local profile opens the docs path only; everything else stays denied")
        void everythingOutsideDocsStaysDenied(String path) throws Exception {
            mockMvc.perform(get(path)).andExpect(deniedBySecurity());
        }

        @Test
        @DisplayName("only GET is public under /docs, even with a valid CSRF token")
        void onlyGetIsPublic() throws Exception {
            mockMvc.perform(post("/docs/openapi.yaml").with(CsrfCookie.valid())).andExpect(deniedBySecurity());
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "/docs/../application.yml",
                    "/docs/%2e%2e/application.yml",
                    "/docs/..%2Fapplication.yml",
                    "/docs/%2E%2E%2Fapplication.yml"
                })
        @DisplayName("a path that climbs out of the docs folders cannot read the application's own files")
        void pathsCannotClimbOutOfTheDocsFolders(String path) throws Exception {
            MvcResult result = mockMvc.perform(get(URI.create(path)))
                    .andExpect(status().is4xxClientError())
                    .andReturn();

            assertThat(bodyOf(result)).doesNotContain("datasource").doesNotContain("BOOKWORM_DB");
        }

        @ParameterizedTest
        @ValueSource(strings = {"/docs/application.yml", "/docs/spring.factories", "/docs/V1__baseline.sql"})
        @DisplayName("the application's own classpath files are not under the served folders")
        void applicationFilesAreNotServed(String path) throws Exception {
            mockMvc.perform(get(path)).andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("the docs configuration and its own security chain exist, next to the main chain")
        void docsBeansExist() {
            assertThat(context.getBeansOfType(DocsResourceConfig.class)).hasSize(1);
            assertThat(context.getBeansOfType(SecurityFilterChain.class)).hasSize(2);
        }
    }

    @Nested
    class WithoutLocalProfile {

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private ApplicationContext context;

        @ParameterizedTest
        @ValueSource(strings = {"/docs/openapi.yaml", "/docs/index.html", "/docs/swagger-initializer.js"})
        @DisplayName("the same URLs are turned away by security, with no redirect and no login challenge")
        void docsAreDenied(String path) throws Exception {
            MvcResult result = mockMvc.perform(get(path))
                    .andExpect(deniedBySecurity())
                    .andExpect(header().doesNotExist("WWW-Authenticate"))
                    .andExpect(header().doesNotExist("Location"))
                    .andReturn();

            assertThat(bodyOf(result)).doesNotContain("openapi: 3.1.0").doesNotContainIgnoringCase("SwaggerUIBundle");
            assertThat(result.getResponse().getHeader("Content-Security-Policy")).isNotEqualTo(DOCS_POLICY);
        }

        @Test
        @DisplayName("neither the docs configuration nor a second security chain exists")
        void noDocsBeansExist() {
            assertThat(context.getBeansOfType(DocsResourceConfig.class)).isEmpty();
            assertThat(context.getBeansOfType(SecurityFilterChain.class)).hasSize(1);
        }
    }
}
