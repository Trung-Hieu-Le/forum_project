package com.forum.shared.error;

import org.springframework.http.HttpStatus;

public class InvalidTokenException extends DomainException {
    public InvalidTokenException(String messageKey) {
        super(HttpStatus.UNAUTHORIZED, messageKey);
    }
}
