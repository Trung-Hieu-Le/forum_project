package com.forum.auth;

import jakarta.validation.constraints.NotBlank;

public record VerifyEmailRequest(
    @NotBlank(message = "{verifyEmail.token.notBlank}")
    String token
) {}
