package com.forum.shared.error;

import org.springframework.http.HttpStatus;

public class ValidationException extends DomainException {
    public ValidationException(String messageKey) {
        super(HttpStatus.BAD_REQUEST, messageKey);
    }
}
