package com.bookworm.platform.correlation;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gives every request a correlation id: a safe inbound value is kept, anything else is replaced by
 * a generated UUID. The id is put on the response before the chain runs, so even a response
 * produced by the security filters carries it.
 */
public class CorrelationIdFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String inbound = request.getHeader(CorrelationIds.HEADER);
        String id = CorrelationIds.isAcceptable(inbound) ? inbound : CorrelationIds.generate();
        request.setAttribute(CorrelationIds.REQUEST_ATTRIBUTE, id);
        response.setHeader(CorrelationIds.HEADER, id);
        MDC.put(CorrelationIds.MDC_KEY, id);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(CorrelationIds.MDC_KEY);
        }
    }
}
