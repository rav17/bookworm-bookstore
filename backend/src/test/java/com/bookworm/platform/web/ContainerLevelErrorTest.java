package com.bookworm.platform.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.BookWormApplication;
import com.bookworm.support.fixtures.FixtureController;
import com.bookworm.support.fixtures.FixtureSecurityConfig;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;

@SpringBootTest(
        classes = BookWormApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/none?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password",
            "bookworm.orders.expiry.enabled=false",
            "bookworm.payments.reconciliation.enabled=false",
            "bookworm.payments.refunds.enabled=false",
            "spring.autoconfigure.exclude="
                    + "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration,"
                    + "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
                    + "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration",
            "spring.main.lazy-initialization=true",
            "server.max-http-request-header-size=8KB"
        })
@Import({FixtureController.class, FixtureSecurityConfig.class, ContainerLevelErrorTest.ErrorDispatchTestConfig.class})
class ContainerLevelErrorTest {

    @LocalServerPort
    private int port;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Test
    void oversizedHeaderIsRejectedWithClientError() throws IOException {
        String header = "X-Oversized: " + "x".repeat(9000);
        RawResponse response = sendRaw("GET /fixture/protected HTTP/1.1\r\n"
                + "Host: localhost\r\n"
                + header
                + "\r\nConnection: close\r\n\r\n");

        report("oversized-header", response.status(), response.headers().get("content-type"), response.body());
        assertClientError(response.status());
        assertNoServerDisclosure(response.headers());
        assertThat(response.body()).contains("HTTP Status 400");
    }

    @Test
    void malformedRequestLineIsRejectedWithClientError() throws IOException {
        RawResponse response = sendRaw("NOT A VALID REQUEST LINE\r\n"
                + "Host: localhost\r\n"
                + "Connection: close\r\n\r\n");

        report("malformed-request-line", response.status(), response.headers().get("content-type"), response.body());
        assertClientError(response.status());
        assertNoServerDisclosure(response.headers());
        assertThat(response.body()).contains("HTTP Status 400");
    }

    @Test
    void firewallRejectedPathIsClientError() throws IOException {
        RawResponse response = sendRaw("GET /fixture/protected;blocked=true HTTP/1.1\r\n"
                + "Host: localhost\r\n"
                + "Connection: close\r\n\r\n");

        report("firewall-path", response.status(), response.headers().get("content-type"), response.body());
        assertClientError(response.status());
        assertProblem(response.status(), response.headers().get("content-type"), response.body(), 400, "MALFORMED_REQUEST");
        // The firewall judged this URI unsafe, so none of it is reflected back.
        assertThat(response.body()).doesNotContain("\"instance\"").doesNotContain("blocked");
        assertCorrelated(response.headers().get("x-correlation-id"), response.body());
        assertSecurityHeaders(response.headers());
        assertNoServerDisclosure(response.headers());
    }

    @Test
    void containerErrorDispatchReturnsClientError() throws Exception {
        HttpResponse<String> response = get("/fixture/protected", "X-Test-Container-Error", "dispatch");

        String contentType = response.headers().firstValue("Content-Type").orElse("");
        report("error-dispatch", response.statusCode(), contentType, response.body());
        assertClientError(response.statusCode());
        assertProblem(response.statusCode(), contentType, response.body(), 404, "NOT_FOUND");
        assertThat(response.body()).contains("\"instance\":\"/fixture/protected\"");
        assertCorrelated(response.headers().firstValue("X-Correlation-Id").orElse(null), response.body());
        assertSecurityHeaders(headersOf(response));
        assertNoServerDisclosure(response);
    }

    @Test
    void notAcceptableErrorDispatchKeepsItsStatus() throws Exception {
        HttpResponse<String> response = get("/fixture/protected", "X-Test-Container-Error", "dispatch-406");

        String contentType = response.headers().firstValue("Content-Type").orElse("");
        report("error-dispatch-406", response.statusCode(), contentType, response.body());
        assertProblem(response.statusCode(), contentType, response.body(), 406, "NOT_ACCEPTABLE");
        assertThat(response.body()).contains("\"instance\":\"/fixture/protected\"");
        assertCorrelated(response.headers().firstValue("X-Correlation-Id").orElse(null), response.body());
        assertSecurityHeaders(headersOf(response));
    }

    @ParameterizedTest
    @CsvSource({"408, REQUEST_TIMEOUT", "429, TOO_MANY_REQUESTS"})
    void unlistedClientErrorDispatchKeepsItsStatus(int expectedStatus, String code) throws Exception {
        HttpResponse<String> response =
                get("/fixture/protected", "X-Test-Container-Error", "dispatch-" + expectedStatus);

        String contentType = response.headers().firstValue("Content-Type").orElse("");
        report("error-dispatch-" + expectedStatus, response.statusCode(), contentType, response.body());
        assertProblem(response.statusCode(), contentType, response.body(), expectedStatus, code);
        assertThat(response.body()).contains("\"instance\":\"/fixture/protected\"");
        assertCorrelated(response.headers().firstValue("X-Correlation-Id").orElse(null), response.body());
        assertSecurityHeaders(headersOf(response));
    }

    @Test
    void anonymousCallOverSocketCarriesSecurityHeadersAndNoSession() throws Exception {
        HttpResponse<String> response = get("/fixture/protected", "X-Test-Container-Error", "none");

        String contentType = response.headers().firstValue("Content-Type").orElse("");
        report("anonymous-401", response.statusCode(), contentType, response.body());
        assertProblem(response.statusCode(), contentType, response.body(), 401, "AUTHENTICATION_REQUIRED");
        assertCorrelated(response.headers().firstValue("X-Correlation-Id").orElse(null), response.body());
        assertSecurityHeaders(headersOf(response));
        assertNoServerDisclosure(response);
        assertThat(response.headers().firstValue("WWW-Authenticate")).isEmpty();
        assertThat(response.headers().allValues("Set-Cookie")).noneMatch(cookie -> cookie.startsWith("JSESSIONID"));
    }

    @Test
    void errorPathIsNotPubliclyReachable() throws Exception {
        HttpResponse<String> response = get("/error", "X-Test-Container-Error", "none");

        String contentType = response.headers().firstValue("Content-Type").orElse("");
        report("direct-error-path", response.statusCode(), contentType, response.body());
        assertProblem(response.statusCode(), contentType, response.body(), 401, "AUTHENTICATION_REQUIRED");
        assertThat(response.body()).contains("\"instance\":\"/error\"");
    }

    private HttpResponse<String> get(String path, String headerName, String headerValue) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header(headerName, headerValue)
                .GET()
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private RawResponse sendRaw(String request) throws IOException {
        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(3000);
            socket.getOutputStream().write(request.getBytes(StandardCharsets.ISO_8859_1));
            socket.getOutputStream().flush();
            byte[] bytes = socket.getInputStream().readAllBytes();
            String wireResponse = new String(bytes, StandardCharsets.ISO_8859_1);
            int bodyStart = wireResponse.indexOf("\r\n\r\n");
            int headersEnd = bodyStart < 0 ? wireResponse.length() : bodyStart;
            String headerBlock = wireResponse.substring(0, headersEnd);
            int statusLineEnd = headerBlock.indexOf("\r\n");
            String statusLine = statusLineEnd < 0 ? headerBlock : headerBlock.substring(0, statusLineEnd);
            int status = statusLine.matches("HTTP/\\d(?:\\.\\d)? \\d{3}.*")
                    ? Integer.parseInt(statusLine.substring(9, 12))
                    : 0;
            Map<String, String> headers = new HashMap<>();
            for (String line : headerBlock.split("\r\n")) {
                int separator = line.indexOf(':');
                if (separator > 0) {
                    headers.put(line.substring(0, separator).trim().toLowerCase(), line.substring(separator + 1).trim());
                }
            }
            String body = bodyStart < 0 ? "" : wireResponse.substring(bodyStart + 4);
            return new RawResponse(status, Map.copyOf(headers), body);
        }
    }

    private static void assertClientError(int status) {
        assertThat(status).isBetween(400, 499);
    }

    private static void assertProblem(int status, String contentType, String body, int expectedStatus, String code) {
        assertThat(status).isEqualTo(expectedStatus);
        assertThat(contentType).startsWith("application/problem+json");
        assertThat(body).contains("\"status\":" + expectedStatus, "\"code\":\"" + code + "\"");
    }

    private static void assertCorrelated(String headerValue, String body) {
        assertThat(headerValue).isNotBlank();
        assertThat(body).contains("\"correlationId\":\"" + headerValue + "\"");
    }

    private static void assertSecurityHeaders(Map<String, String> headers) {
        assertThat(headers)
                .containsEntry("x-content-type-options", "nosniff")
                .containsEntry("x-frame-options", "DENY")
                .containsEntry("content-security-policy", "default-src 'none'; frame-ancestors 'none'");
        assertThat(headers.get("cache-control")).contains("no-store");
    }

    private static Map<String, String> headersOf(HttpResponse<?> response) {
        Map<String, String> headers = new HashMap<>();
        response.headers().map().forEach((name, values) -> headers.put(name.toLowerCase(), values.getFirst()));
        return headers;
    }

    private static void assertNoServerDisclosure(Map<String, String> headers) {
        assertThat(headers).doesNotContainKeys("server", "x-powered-by");
    }

    private static void assertNoServerDisclosure(HttpResponse<?> response) {
        assertThat(response.headers().firstValue("Server")).isEmpty();
        assertThat(response.headers().firstValue("X-Powered-By")).isEmpty();
    }

    private static void report(String caseName, int status, String contentType, String body) {
        System.out.printf(
                "T064 case=%s status=%d contentType=%s body=%s%n",
                caseName, status, contentType, body.replaceAll("\\s+", " "));
    }

    private record RawResponse(int status, Map<String, String> headers, String body) {}

    @TestConfiguration(proxyBeanMethods = false)
    static class ErrorDispatchTestConfig {

        @Bean
        FilterRegistrationBean<ErrorDispatchTriggerFilter> errorDispatchTriggerFilter() {
            FilterRegistrationBean<ErrorDispatchTriggerFilter> registration =
                    new FilterRegistrationBean<>(new ErrorDispatchTriggerFilter());
            registration.setDispatcherTypes(EnumSet.of(DispatcherType.REQUEST, DispatcherType.ERROR));
            registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 5);
            return registration;
        }
    }

    private static final class ErrorDispatchTriggerFilter extends OncePerRequestFilter {

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            if (request.getDispatcherType() == DispatcherType.REQUEST) {
                String trigger = request.getHeader("X-Test-Container-Error");
                if ("dispatch".equals(trigger)) {
                    response.sendError(HttpServletResponse.SC_NOT_FOUND);
                    return;
                }
                if ("dispatch-406".equals(trigger)) {
                    response.sendError(HttpServletResponse.SC_NOT_ACCEPTABLE);
                    return;
                }
                if ("dispatch-408".equals(trigger)) {
                    response.sendError(408);
                    return;
                }
                if ("dispatch-429".equals(trigger)) {
                    response.sendError(429);
                    return;
                }
            }
            chain.doFilter(request, response);
        }
    }
}
