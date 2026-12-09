package com.forum.shared.error;

import org.springframework.http.HttpStatus;

public class UserNotFoundException extends DomainException {
    public UserNotFoundException(String messageKey) {
        super(HttpStatus.NOT_FOUND, messageKey);
    }
}
