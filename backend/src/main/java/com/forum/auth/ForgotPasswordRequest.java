package com.forum.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record ForgotPasswordRequest(
    @NotBlank(message = "{forgotPassword.email.notBlank}")
    @Email(message = "{forgotPassword.email.invalid}")
    String email
) {}
