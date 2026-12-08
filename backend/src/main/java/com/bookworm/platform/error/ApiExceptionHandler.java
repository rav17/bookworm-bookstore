package com.bookworm.platform.error;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.contract.model.FieldError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.Errors;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Every error that escapes a controller leaves through {@link ProblemFactory}, so it always carries
 * {@code code} and {@code correlationId} (FR-011, FR-014).
 *
 * <ul>
 *   <li>Validation failures name each offending field and the reason, never the rejected value. Reasons
 *       are the constraint's own message, so a custom message must not interpolate
 *       {@code ${validatedValue}}.
 *   <li>Security exceptions are re-thrown untouched. The catch-all below would otherwise turn a
 *       method-security denial or an authentication failure raised inside MVC into a 500; rethrowing
 *       lets the security filter chain answer with its own 401 or 403 problem.
 *   <li>Anything unexpected is a generic 500. The caller learns nothing; the log gets one ERROR record
 *       built by {@link SanitizedFailure}, tied to the response by the correlation id in the MDC.
 * </ul>
 *
 * Service-layer validation ({@code ConstraintViolationException} from a {@code @Validated} service) is
 * deliberately not a 400: the caller did not send that value to the service, so it is a server fault.
 * Method constraints rooted at an MVC controller are request validation and return a safe 400 instead.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ServiceUnavailableException.class)
    ResponseEntity<ProblemDetail> handleServiceUnavailable(ServiceUnavailableException ex, HttpServletRequest request) {
        // Class name only: a driver message can carry hostnames, URLs or credentials.
        Throwable cause = ex.getCause();
        log.warn("Dependency unavailable: {}", cause == null ? "unknown" : cause.getClass().getName());
        ProblemDetail problem = ProblemFactory.create(ErrorCode.SERVICE_UNAVAILABLE, request);
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    @ExceptionHandler(ResourceConflictException.class)
    ResponseEntity<ProblemDetail> handleResourceConflict(ResourceConflictException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemFactory.create(ErrorCode.RESOURCE_CONFLICT, request);
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    @ExceptionHandler(PaymentInProgressException.class)
    ResponseEntity<ProblemDetail> handlePaymentInProgress(
            PaymentInProgressException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemFactory.create(ErrorCode.PAYMENT_IN_PROGRESS, request);
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    @ExceptionHandler(IdempotencyKeyReusedException.class)
    ResponseEntity<ProblemDetail> handleIdempotencyKeyReused(
            IdempotencyKeyReusedException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemFactory.create(ErrorCode.IDEMPOTENCY_KEY_REUSED, request);
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    @ExceptionHandler(BuyAgainUnavailableException.class)
    ResponseEntity<ProblemDetail> handleBuyAgainUnavailable(
            BuyAgainUnavailableException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemFactory.create(ErrorCode.BUY_AGAIN_UNAVAILABLE, request);
        problem.setProperty("errors", ex.errors());
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    ResponseEntity<ProblemDetail> handleResourceNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemFactory.create(ErrorCode.NOT_FOUND, request);
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    ResponseEntity<ProblemDetail> handleInvalidCredentials(
            InvalidCredentialsException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemFactory.create(ErrorCode.INVALID_CREDENTIALS, request);
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    @ExceptionHandler(RequestValidationException.class)
    ResponseEntity<ProblemDetail> handleRequestValidation(
            RequestValidationException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemFactory.create(ErrorCode.VALIDATION_FAILED, request);
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    @ExceptionHandler(TooManyRequestsException.class)
    ResponseEntity<ProblemDetail> handleTooManyRequests(TooManyRequestsException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemFactory.create(ErrorCode.TOO_MANY_REQUESTS, request);
        return ResponseEntity.status(problem.getStatus())
                .header(HttpHeaders.RETRY_AFTER, Long.toString(ex.retryAfterSeconds()))
                .body(problem);
    }

    // Re-throwing the original exception makes the resolver step aside, so it reaches ExceptionTranslationFilter.
    @ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})
    void rethrowSecurityException(Exception ex) throws Exception {
        throw ex;
    }

    @ExceptionHandler(PayloadTooLargeException.class)
    ResponseEntity<ProblemDetail> handlePayloadTooLarge(PayloadTooLargeException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemFactory.create(ErrorCode.PAYLOAD_TOO_LARGE, request);
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception ex, HttpServletRequest request) {
        if (ex instanceof ConstraintViolationException validation && isControllerValidation(validation)) {
            List<FieldError> errors = validation.getConstraintViolations().stream()
                    .sorted(Comparator.comparing(violation -> violation.getPropertyPath().toString()))
                    .map(ApiExceptionHandler::controllerViolation)
                    .toList();
            return problemResponse(
                    ex,
                    ErrorCode.VALIDATION_FAILED,
                    errors,
                    HttpHeaders.EMPTY,
                    new ServletWebRequest(request));
        }
        logUnexpected(ex);
        ProblemDetail problem = ProblemFactory.create(ErrorCode.INTERNAL_ERROR, request);
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return problemResponse(ex, ErrorCode.VALIDATION_FAILED, violations(ex.getBindingResult()), headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldError> violations = new ArrayList<>();
        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            if (result instanceof ParameterErrors errors) {
                violations.addAll(violations(errors));
            } else {
                String name = parameterName(result.getMethodParameter());
                result.getResolvableErrors().forEach(error -> violations.add(violation(name, error)));
            }
        }
        ex.getCrossParameterValidationResults().forEach(error -> violations.add(violation("request", error)));
        return problemResponse(ex, ErrorCode.VALIDATION_FAILED, violations, headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // The body reader wraps whatever its stream threw, so an oversized body arrives here as a cause.
        ErrorCode code = hasCause(ex, PayloadTooLargeException.class)
                ? ErrorCode.PAYLOAD_TOO_LARGE
                : ErrorCode.MALFORMED_REQUEST;
        return problemResponse(ex, code, List.of(), headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        // The base class passes a null body for exceptions that are ErrorResponses, and builds it later.
        if ((body == null || body instanceof ProblemDetail) && request instanceof ServletWebRequest servletRequest) {
            ErrorCode code = codeFor(ex, statusCode);
            if (code != null) {
                if (code == ErrorCode.INTERNAL_ERROR) {
                    logUnexpected(ex);
                }
                ProblemDetail problem = ProblemFactory.create(code, servletRequest.getRequest());
                return super.handleExceptionInternal(ex, problem, headers, ProblemFactory.statusOf(code), request);
            }
        }
        return super.handleExceptionInternal(ex, body, headers, statusCode, request);
    }

    // The base-class call is deliberate: it keeps the body built here, which handleExceptionInternal above would rebuild.
    private ResponseEntity<Object> problemResponse(
            Exception ex, ErrorCode code, List<FieldError> violations, HttpHeaders headers, WebRequest request) {
        ProblemDetail problem = ProblemFactory.create(code, ((ServletWebRequest) request).getRequest());
        if (!violations.isEmpty()) {
            problem.setProperty("errors", violations);
        }
        return super.handleExceptionInternal(ex, problem, headers, ProblemFactory.statusOf(code), request);
    }

    private static boolean isControllerValidation(ConstraintViolationException exception) {
        return !exception.getConstraintViolations().isEmpty()
                && exception.getConstraintViolations().stream()
                        .allMatch(violation -> violation.getRootBeanClass().isAnnotationPresent(RestController.class));
    }

    private static FieldError controllerViolation(ConstraintViolation<?> violation) {
        String field = "request";
        for (Path.Node node : violation.getPropertyPath()) {
            if (node.getName() != null) {
                field = node.getName();
            }
        }
        return new FieldError(field, "is invalid");
    }

    private static List<FieldError> violations(Errors errors) {
        return errors.getAllErrors().stream()
                .map(error -> violation(fieldName(error), error))
                .toList();
    }

    private static String fieldName(ObjectError error) {
        return error instanceof org.springframework.validation.FieldError field
                ? field.getField()
                : error.getObjectName();
    }

    private static FieldError violation(String field, MessageSourceResolvable error) {
        String reason = error.getDefaultMessage();
        return new FieldError(field, reason == null ? "is invalid" : reason);
    }

    // Parameter names need the compiler's -parameters flag, which the Spring Boot parent turns on.
    private static String parameterName(MethodParameter parameter) {
        String name = parameter.getParameterName();
        return name == null ? "argument" : name;
    }

    private static boolean hasCause(Throwable failure, Class<? extends Throwable> type) {
        Throwable current = failure;
        for (int depth = 0; current != null && depth < 8; depth++, current = current.getCause()) {
            if (type.isInstance(current)) {
                return true;
            }
        }
        return false;
    }

    private static void logUnexpected(Throwable failure) {
        log.error("Unexpected failure; the caller received a generic 500", SanitizedFailure.of(failure));
    }

    // Returns null for a status with no code in the contract; such a problem is passed through untouched.
    private static ErrorCode codeFor(Exception ex, HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> ex instanceof MethodArgumentNotValidException || ex instanceof HandlerMethodValidationException
                    ? ErrorCode.VALIDATION_FAILED
                    : ErrorCode.MALFORMED_REQUEST;
            case 404 -> ErrorCode.NOT_FOUND;
            case 405 -> ErrorCode.METHOD_NOT_ALLOWED;
            case 406 -> ErrorCode.NOT_ACCEPTABLE;
            case 413 -> ErrorCode.PAYLOAD_TOO_LARGE;
            case 415 -> ErrorCode.UNSUPPORTED_MEDIA_TYPE;
            case 500 -> ErrorCode.INTERNAL_ERROR;
            case 503 -> ErrorCode.SERVICE_UNAVAILABLE;
            default -> null;
        };
    }
}
