package com.bookworm.support.fixtures;

import com.bookworm.platform.error.PayloadTooLargeException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * Test-only endpoints that let the cross-cutting rules (deny by default, problem format, logging,
 * body limit) be proven before any real feature exists. Spring only treats a {@code @Controller}
 * as a handler, so this class has to be one; {@code @TestComponent} is what keeps it out of
 * component scanning (Boot's TestTypeExcludeFilter), so it never reaches a running application or
 * another test's context. A test opts in with {@code @Import}. Paths never start with
 * {@code /api/}, which keeps them outside the contract-drift comparison.
 */
@TestComponent
@Controller
@RequestMapping("/fixture")
@ResponseBody
public class FixtureController {

    public static final String SENTINEL = "SENTINEL_SECRET_1";

    public record Echo(@NotBlank String name, @Min(1) int quantity) {}

    @GetMapping("/protected")
    public Map<String, String> protectedResource() {
        return Map.of("status", "ok");
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, String> adminResource() {
        return Map.of("status", "admin");
    }

    @PostMapping("/echo")
    public Echo echo(@Valid @RequestBody Echo body) {
        return body;
    }

    // A constraint on a bare parameter (not a body) is reported as a HandlerMethodValidationException.
    @GetMapping("/page")
    public Map<String, Integer> page(@RequestParam @Min(1) int size) {
        return Map.of("size", size);
    }

    @GetMapping("/boom")
    public Map<String, String> boom() {
        throw new IllegalStateException(SENTINEL);
    }

    @GetMapping("/integrity")
    public Map<String, String> integrityFailure() {
        throw new DataIntegrityViolationException(SENTINEL);
    }

    @PostMapping("/session-timeout")
    public Map<String, Integer> sessionTimeout(HttpServletRequest request) {
        request.getSession(false).setMaxInactiveInterval(1);
        return Map.of("maxInactiveInterval", request.getSession(false).getMaxInactiveInterval());
    }

    @GetMapping("/oversized")
    public Map<String, String> oversized() throws PayloadTooLargeException {
        throw new PayloadTooLargeException(25);
    }

    // A security exception raised from inside MVC: a catch-all advice must not turn it into a 500.
    @GetMapping("/unauthenticated")
    public Map<String, String> unauthenticated() {
        throw new BadCredentialsException(SENTINEL);
    }

    // Answers after a short, fixed pause, so a test can hold a request open while it does something else.
    @GetMapping("/slow-body")
    public Map<String, String> slowBody() throws InterruptedException {
        Thread.sleep(100);
        return Map.of("status", "slow");
    }
}
