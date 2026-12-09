package com.forum.shared.error;

import org.springframework.http.HttpStatus;

public class DuplicateResourceException extends DomainException {
    public DuplicateResourceException(String messageKey) {
        super(HttpStatus.CONFLICT, messageKey);
    }
}
