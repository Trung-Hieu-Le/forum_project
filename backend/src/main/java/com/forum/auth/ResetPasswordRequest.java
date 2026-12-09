package com.forum.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.forum.user.User;

public record ResetPasswordRequest(
    @NotBlank(message = "{resetPassword.token.notBlank}")
    @Pattern(regexp = "^[a-zA-Z0-9_-]+$", message = "{resetPassword.token.invalid}")
    @Size(max = User.RESET_TOKEN_MAX, message = "{resetPassword.token.tooLong}")
    String token,
    @NotBlank(message = "{resetPassword.newPassword.notBlank}")
    @Size(min = User.PASSWORD_MIN, max = User.PASSWORD_MAX, message = "{password.size}")
    @NotCommonPassword
    String newPassword,
    @NotBlank(message = "{resetPassword.confirmPassword.notBlank}")
    @Size(min = User.PASSWORD_MIN, message = "{resetPassword.confirmPassword.size}")
    String confirmPassword
) {}
