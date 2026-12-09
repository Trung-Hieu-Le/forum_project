package com.forum.shared.error;

import org.springframework.http.HttpStatus;

public class ForbiddenException extends DomainException {
    public ForbiddenException(String messageKey) {
        super(HttpStatus.FORBIDDEN, messageKey);
    }
}
