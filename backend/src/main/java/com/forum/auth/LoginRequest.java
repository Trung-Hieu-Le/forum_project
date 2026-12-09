package com.forum.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.forum.user.User;

public record LoginRequest(
    @NotBlank(message = "{login.username.notBlank}")
    @Size(min = User.USERNAME_MIN, max = User.USERNAME_MAX, message = "{login.username.size}")
    String username,
    @NotBlank(message = "{login.password.notBlank}")
    @Size(min = User.LOGIN_PASSWORD_MIN, max = User.PASSWORD_MAX, message = "{login.password.size}")
    String password
) {}
