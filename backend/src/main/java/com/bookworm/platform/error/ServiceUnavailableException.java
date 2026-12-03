package com.bookworm.platform.error;

/**
 * A dependency the request needs cannot be reached. The response is always the generic 503
 * problem; the cause is for the log only and is never copied into the response.
 */
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException() {
        super("Service unavailable");
    }

    public ServiceUnavailableException(Throwable cause) {
        super("Service unavailable", cause);
    }
}
