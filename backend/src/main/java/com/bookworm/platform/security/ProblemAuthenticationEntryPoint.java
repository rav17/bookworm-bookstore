package com.bookworm.platform.security;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.error.ProblemWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

/**
 * Answers an anonymous caller with the 401 problem. It sends no {@code WWW-Authenticate}
 * challenge (there is no login mechanism to challenge for) and no redirect.
 */
final class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ProblemWriter problems;

    ProblemAuthenticationEntryPoint(ProblemWriter problems) {
        this.problems = problems;
    }

    @Override
    public void commence(
            HttpServletRequest request, HttpServletResponse response, AuthenticationException authException)
            throws IOException {
        problems.write(ErrorCode.AUTHENTICATION_REQUIRED, request, response);
    }
}
