package com.forum.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.forum.user.User;

public record ChangePasswordRequest(
    @NotBlank(message = "{changePassword.currentPassword.notBlank}")
    String currentPassword,
    @NotBlank(message = "{changePassword.newPassword.notBlank}")
    @Size(min = User.PASSWORD_MIN, max = User.PASSWORD_MAX, message = "{password.size}")
    @NotCommonPassword
    String newPassword,
    @NotBlank(message = "{changePassword.confirmPassword.notBlank}")
    @Size(min = User.PASSWORD_MIN, message = "{changePassword.confirmPassword.size}")
    String confirmPassword
) {}
