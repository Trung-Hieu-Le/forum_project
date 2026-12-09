package com.forum.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.forum.user.User;

public record RegisterRequest(
    @NotBlank(message = "{register.username.notBlank}")
    @Size(min = User.USERNAME_MIN, max = User.USERNAME_MAX, message = "{register.username.size}")
    String username,
    @NotBlank(message = "{register.email.notBlank}")
    @Email(message = "{register.email.invalid}")
    String email,
    @NotBlank(message = "{register.fullname.notBlank}")
    @Size(min = User.FULLNAME_MIN, max = User.FULLNAME_MAX, message = "{register.fullname.size}")
    String fullname,
    // Phone: international format (optional), allow +, digits, hyphens, spaces
    @Pattern(regexp = User.PHONE_REGEX, message = "{register.phone.invalid}")
    String phone,
    @NotBlank(message = "{register.password.notBlank}")
    @Size(min = User.PASSWORD_MIN, max = User.PASSWORD_MAX, message = "{password.size}")
    @NotCommonPassword
    String password,
    @NotBlank(message = "{register.confirmPassword.notBlank}")
    @Size(min = User.PASSWORD_MIN, message = "{register.confirmPassword.size}")
    String confirmPassword
) {}
