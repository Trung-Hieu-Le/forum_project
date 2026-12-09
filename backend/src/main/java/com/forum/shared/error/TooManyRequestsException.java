package com.forum.shared.error;

import org.springframework.http.HttpStatus;

public class TooManyRequestsException extends DomainException {
    public TooManyRequestsException(String messageKey) {
        super(HttpStatus.TOO_MANY_REQUESTS, messageKey);
    }
}
