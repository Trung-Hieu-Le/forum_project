package com.forum.shared.error;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends DomainException {
    public ResourceNotFoundException(String messageKey) {
        super(HttpStatus.NOT_FOUND, messageKey);
    }
}
