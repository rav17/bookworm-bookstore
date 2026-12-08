package com.bookworm.member.web;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.error.ProblemWriter;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Ticker;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

public final class AuthenticationRateLimitFilter extends OncePerRequestFilter {

    private static final String REGISTRATION_PATH = "/api/v1/members";
    private static final String SESSION_PATH = "/api/v1/auth/session";
    private static final Duration REGISTRATION_WINDOW = Duration.ofHours(1);
    private static final Duration SIGN_IN_WINDOW = Duration.ofMinutes(15);
    private static final int MAX_REGISTRATION_ATTEMPTS = 5;
    private static final int MAX_FAILED_SIGN_INS = 5;

    private final Cache<String, AuthenticationAttemptWindow> attempts;
    private final Ticker ticker;
    private final ProblemWriter problems;

    AuthenticationRateLimitFilter(
            Cache<String, AuthenticationAttemptWindow> attempts, Ticker ticker, JsonMapper jsonMapper) {
        this.attempts = attempts;
        this.ticker = ticker;
        this.problems = new ProblemWriter(jsonMapper);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        boolean registration = request.getMethod().equals("POST") && path.endsWith(REGISTRATION_PATH);
        boolean signIn = request.getMethod().equals("POST") && path.endsWith(SESSION_PATH);
        if (!registration && !signIn) {
            chain.doFilter(request, response);
            return;
        }

        Duration windowDuration = registration ? REGISTRATION_WINDOW : SIGN_IN_WINDOW;
        int limit = registration ? MAX_REGISTRATION_ATTEMPTS : MAX_FAILED_SIGN_INS;
        String cacheKey = (registration ? "registration:" : "signin:") + request.getRemoteAddr();
        Reservation reservation = reserve(cacheKey, limit, windowDuration);
        if (!reservation.allowed()) {
            response.setHeader("Retry-After", Long.toString(reservation.window()
                    .retryAfterSeconds(ticker.read(), windowDuration)));
            problems.write(ErrorCode.TOO_MANY_REQUESTS, request, response);
            return;
        }

        if (registration) {
            chain.doFilter(request, response);
            return;
        }

        try {
            chain.doFilter(request, response);
        } finally {
            if (response.getStatus() != HttpStatus.UNAUTHORIZED.value()) {
                reservation.window().release();
            }
        }
    }

    private Reservation reserve(String key, int limit, Duration windowDuration) {
        long now = ticker.read();
        AtomicReference<Reservation> reservation = new AtomicReference<>();
        attempts.asMap().compute(key, (ignored, current) -> {
            AuthenticationAttemptWindow window =
                    current == null || current.isExpired(now, windowDuration)
                            ? new AuthenticationAttemptWindow(now)
                            : current;
            boolean allowed = window.reserve(limit);
            reservation.set(new Reservation(window, allowed));
            return window;
        });
        return reservation.get();
    }

    private record Reservation(AuthenticationAttemptWindow window, boolean allowed) {}
}
