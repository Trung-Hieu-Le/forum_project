package com.forum.shared.error;

import org.springframework.http.HttpStatus;

/**
 * A business-rule failure the client can understand. The message is an i18n key (optionally followed by
 * {@code ,argument}); {@link GlobalExceptionHandler} turns it into a localized RFC 9457 problem response.
 */
public abstract class DomainException extends RuntimeException {

    private final HttpStatus status;

    protected DomainException(HttpStatus status, String messageKey) {
        super(messageKey);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
