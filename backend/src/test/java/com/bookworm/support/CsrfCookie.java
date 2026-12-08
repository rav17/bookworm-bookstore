package com.bookworm.support;

import jakarta.servlet.http.Cookie;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * The browser's half of the cookie double-submit CSRF protocol: the {@code XSRF-TOKEN} cookie and
 * the same value echoed in {@code X-XSRF-TOKEN}. Tests use this instead of spring-security-test's
 * {@code csrf()}, which permanently swaps the shared {@code CsrfFilter}'s repository for a
 * session-backed one in the cached test context. That would hide the real cookie repository and
 * make later tests in the same context create sessions the application never creates.
 */
public final class CsrfCookie {

    public static final String COOKIE = "XSRF-TOKEN";
    public static final String HEADER = "X-XSRF-TOKEN";
    private static final String TOKEN = "test-csrf-token-0123456789";

    private CsrfCookie() {
    }

    /** A matching cookie and header, as an SPA sends them. */
    public static RequestPostProcessor valid() {
        return request -> {
            request.setCookies(new Cookie(COOKIE, TOKEN));
            request.addHeader(HEADER, TOKEN);
            return request;
        };
    }

    /** MockMvc sessions do not add the cookie required by the OpenAPI session-security check. */
    public static RequestPostProcessor validWithSession(String sessionId) {
        return request -> {
            valid().postProcessRequest(request);
            request.setCookies(new Cookie(COOKIE, TOKEN), new Cookie("JSESSIONID", sessionId));
            return request;
        };
    }

    /** A header that does not match the cookie. */
    public static RequestPostProcessor mismatched() {
        return request -> {
            request.setCookies(new Cookie(COOKIE, TOKEN));
            request.addHeader(HEADER, TOKEN + "-different");
            return request;
        };
    }

    /** The cookie alone, without the header an attacker's cross-site form could not add. */
    public static RequestPostProcessor cookieOnly() {
        return request -> {
            request.setCookies(new Cookie(COOKIE, TOKEN));
            return request;
        };
    }
}
