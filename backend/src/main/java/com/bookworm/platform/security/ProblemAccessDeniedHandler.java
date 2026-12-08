package com.bookworm.platform.security;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.error.ProblemWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * Answers a denied request with the right problem for who is asking: an anonymous caller (for
 * example one whose state-changing call lacks a CSRF token) has not authenticated, so it gets 401;
 * a caller who is authenticated but not allowed gets 403.
 */
final class ProblemAccessDeniedHandler implements AccessDeniedHandler {

    private final AuthenticationTrustResolver trustResolver = new AuthenticationTrustResolverImpl();
    private final ProblemWriter problems;

    ProblemAccessDeniedHandler(ProblemWriter problems) {
        this.problems = problems;
    }

    @Override
    public void handle(
            HttpServletRequest request, HttpServletResponse response, AccessDeniedException accessDeniedException)
            throws IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean anonymous = authentication == null || trustResolver.isAnonymous(authentication);
        boolean publicAuthenticationRequest = request.getMethod().equals("POST")
                && (request.getRequestURI().endsWith("/api/v1/members")
                        || request.getRequestURI().endsWith("/api/v1/auth/session"));
        ErrorCode code = publicAuthenticationRequest
                ? ErrorCode.ACCESS_DENIED
                : anonymous ? ErrorCode.AUTHENTICATION_REQUIRED : ErrorCode.ACCESS_DENIED;
        problems.write(code, request, response);
    }
}
