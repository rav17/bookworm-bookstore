package com.bookworm.platform.error;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.correlation.CorrelationIds;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/**
 * Single place that turns an {@link ErrorCode} into the response body. Status and title are fixed
 * per code and never include request data, so two triggers of one code are indistinguishable
 * apart from {@code instance} and {@code correlationId}.
 */
public final class ProblemFactory {

    private record Descriptor(HttpStatus status, String title) {}

    private static final URI ABOUT_BLANK = URI.create("about:blank");

    private ProblemFactory() {}

    public static ProblemDetail create(ErrorCode code, HttpServletRequest request) {
        return create(code, request, request.getRequestURI());
    }

    public static ProblemDetail create(ErrorCode code, HttpServletRequest request, String instancePath) {
        Descriptor descriptor = describe(code);
        ProblemDetail problem = ProblemDetail.forStatus(descriptor.status());
        // The contract requires "type"; Spring leaves it unset, which would omit the member.
        problem.setType(ABOUT_BLANK);
        problem.setTitle(descriptor.title());
        problem.setProperty("code", code.getValue());
        problem.setProperty("correlationId", correlationId(request));
        URI instance = instance(instancePath);
        if (instance != null) {
            problem.setInstance(instance);
        }
        return problem;
    }

    public static HttpStatus statusOf(ErrorCode code) {
        return describe(code).status();
    }

    public static String titleOf(ErrorCode code) {
        return describe(code).title();
    }

    // No default branch: a code added to the contract fails compilation until it is given a status and title.
    private static Descriptor describe(ErrorCode code) {
        return switch (code) {
            case AUTHENTICATION_REQUIRED -> new Descriptor(HttpStatus.UNAUTHORIZED, "Authentication required");
            case INVALID_CREDENTIALS -> new Descriptor(HttpStatus.UNAUTHORIZED, "Invalid credentials");
            case ACCESS_DENIED -> new Descriptor(HttpStatus.FORBIDDEN, "Access denied");
            case VALIDATION_FAILED -> new Descriptor(HttpStatus.BAD_REQUEST, "Request validation failed");
            case MALFORMED_REQUEST -> new Descriptor(HttpStatus.BAD_REQUEST, "Malformed request");
            case UNSUPPORTED_MEDIA_TYPE ->
                new Descriptor(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported media type");
            case METHOD_NOT_ALLOWED -> new Descriptor(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed");
            case NOT_FOUND -> new Descriptor(HttpStatus.NOT_FOUND, "Resource not found");
            case RESOURCE_CONFLICT -> new Descriptor(HttpStatus.CONFLICT, "Resource conflict");
            case PAYMENT_IN_PROGRESS -> new Descriptor(HttpStatus.CONFLICT, "Payment in progress");
            case IDEMPOTENCY_KEY_REUSED -> new Descriptor(HttpStatus.UNPROCESSABLE_ENTITY, "Idempotency key reused");
            case BUY_AGAIN_UNAVAILABLE -> new Descriptor(HttpStatus.CONFLICT, "Buy Again unavailable");
            case NOT_ACCEPTABLE -> new Descriptor(HttpStatus.NOT_ACCEPTABLE, "Not acceptable");
            case REQUEST_TIMEOUT -> new Descriptor(HttpStatus.REQUEST_TIMEOUT, "Request timeout");
            case PAYLOAD_TOO_LARGE -> new Descriptor(HttpStatus.CONTENT_TOO_LARGE, "Request body too large");
            case SERVICE_UNAVAILABLE -> new Descriptor(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable");
            case TOO_MANY_REQUESTS -> new Descriptor(HttpStatus.TOO_MANY_REQUESTS, "Too many requests");
            case INTERNAL_ERROR -> new Descriptor(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error");
        };
    }

    private static String correlationId(HttpServletRequest request) {
        Object attribute = request.getAttribute(CorrelationIds.REQUEST_ATTRIBUTE);
        if (attribute instanceof String id && CorrelationIds.isAcceptable(id)) {
            return id;
        }
        return CorrelationIds.generate();
    }

    // A path that is not a valid URI reference must never turn error handling into a second failure.
    private static URI instance(String path) {
        if (path == null) {
            return null;
        }
        try {
            return URI.create(path);
        } catch (IllegalArgumentException notAUri) {
            return null;
        }
    }
}
