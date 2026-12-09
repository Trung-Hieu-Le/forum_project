package com.forum.shared.error;

import org.springframework.http.HttpStatus;

public class AuthException extends DomainException {
    public AuthException(String messageKey) {
        super(HttpStatus.UNAUTHORIZED, messageKey);
    }
}
