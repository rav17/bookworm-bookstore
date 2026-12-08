package com.bookworm.member;

import static org.assertj.core.api.Assertions.assertThat;

import com.bookworm.BookWormApplication;
import com.bookworm.support.DatabaseBackedTest;
import com.bookworm.support.fixtures.FixtureController;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(
        classes = BookWormApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password",
            "server.servlet.session.cookie.secure=false"
        })
@Import(FixtureController.class)
class MemberSessionExpiryIntegrationTest extends DatabaseBackedTest {

    private static final String PASSWORD = "  Member-Password-123  ";

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
    private final HttpClient httpClient = HttpClient.newBuilder()
            .cookieHandler(cookies)
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @Test
    void sessionAuthenticatesBeforeAndIsRejectedAfterInactivityExpiry() throws Exception {
        URI origin = origin();
        assertThat(send("GET", "/api/v1/csrf", null, false).statusCode())
                .isEqualTo(HttpStatus.NO_CONTENT.value());
        assertThat(csrfToken(origin)).isNotBlank();

        String username = "expiry" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String registration = "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}";
        assertThat(send("POST", "/api/v1/members", registration, true).statusCode())
                .isEqualTo(HttpStatus.CREATED.value());
        String login = "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}";
        assertThat(send("POST", "/api/v1/auth/session", login, true).statusCode())
                .isEqualTo(HttpStatus.OK.value());
        assertThat(cookies.getCookieStore().get(origin).stream())
                .anyMatch(cookie -> "JSESSIONID".equals(cookie.getName()));
        assertThat(send("POST", "/fixture/session-timeout", "{}", true).body())
                .contains("\"maxInactiveInterval\":1");

        HttpResponse<String> beforeTimeout = send("GET", "/api/v1/members/me", null, false);
        assertThat(beforeTimeout.statusCode()).isEqualTo(HttpStatus.OK.value());
        assertThat(beforeTimeout.body()).contains(username);

        Thread.sleep(2_500);
        HttpResponse<String> afterTimeout = send("GET", "/api/v1/members/me", null, false);
        assertThat(afterTimeout.statusCode()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
        assertThat(afterTimeout.body()).contains("\"code\":\"AUTHENTICATION_REQUIRED\"");
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM member_account WHERE username = ?",
                        Integer.class,
                        username))
                .isEqualTo(1);
    }

    private HttpResponse<String> send(String method, String path, String body, boolean includeCsrf)
            throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(origin().resolve(path))
                .timeout(Duration.ofSeconds(8));
        if (includeCsrf) {
            request.header("X-XSRF-TOKEN", csrfToken(origin()));
        }
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json");
            request.method(method, HttpRequest.BodyPublishers.ofString(body));
        }
        return httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String csrfToken(URI origin) {
        return cookies.getCookieStore().get(origin).stream()
                .filter(cookie -> "XSRF-TOKEN".equals(cookie.getName()))
                .map(HttpCookie::getValue)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("CSRF bootstrap did not return its token cookie"));
    }

    private URI origin() {
        return URI.create("http://127.0.0.1:" + port);
    }
}
