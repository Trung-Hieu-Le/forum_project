package com.forum.exception;

import com.forum.dto.response.ApiResponse;
import com.forum.enums.NotificationType;
import com.forum.util.MessageUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private final MessageUtil messageUtil;

    public GlobalExceptionHandler(MessageUtil messageUtil) {
        this.messageUtil = messageUtil;
    }

    @ExceptionHandler(AuthException.class)
    public ResponseEntity<ApiResponse> handleAuthException(AuthException e) {
        log.warn("Authentication error: {}", e.getMessage());
        String message = messageUtil.resolveErrorMessage(e);
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(new ApiResponse("error", NotificationType.ERROR, message));
    }

    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<ApiResponse> handleValidationException(ValidationException e) {
        String message = messageUtil.resolveErrorMessage(e);
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(new ApiResponse("error", NotificationType.ERROR, message));
    }

    @ExceptionHandler(UserNotFoundException.class)
    public ResponseEntity<ApiResponse> handleUserNotFoundException(UserNotFoundException e) {
        String message = messageUtil.resolveErrorMessage(e);
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(new ApiResponse("error", NotificationType.ERROR, message));
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse> handleResourceNotFoundException(ResourceNotFoundException e) {
        String message = messageUtil.resolveErrorMessage(e);
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(new ApiResponse("error", NotificationType.ERROR, message));
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ApiResponse> handleDuplicateResourceException(DuplicateResourceException e) {
        String message = messageUtil.resolveErrorMessage(e);
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(new ApiResponse("error", NotificationType.ERROR, message));
    }

    @ExceptionHandler(InvalidTokenException.class)
    public ResponseEntity<ApiResponse> handleInvalidTokenException(InvalidTokenException e) {
        log.warn("Invalid token error: {}", e.getMessage());
        String message = messageUtil.resolveErrorMessage(e);
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(new ApiResponse("error", NotificationType.ERROR, message));
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ApiResponse> handleForbiddenException(ForbiddenException e) {
        String message = messageUtil.resolveErrorMessage(e);
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(new ApiResponse("error", NotificationType.ERROR, message));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse> handleAccessDeniedException(AccessDeniedException e) {
        String message = messageUtil.getMessage("error.access.denied", null);
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(new ApiResponse("error", NotificationType.ERROR, message));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse> handleValidationErrors(MethodArgumentNotValidException e) {
        String validationMessage = messageUtil.getMessage("validation.failed", null);
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(new ApiResponse("error", NotificationType.ERROR, validationMessage));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse> handleGenericException(Exception e) {
        log.error("Unexpected error: {}", e.getClass().getSimpleName(), e);
        String message = messageUtil.getMessage("error.internal", null);
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ApiResponse("error", NotificationType.ERROR, message));
    }
}
