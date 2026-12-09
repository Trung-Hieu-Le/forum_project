package com.forum.admin;

import com.forum.user.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AdminUpdateUserRequest(
    @NotBlank(message = "{admin.user.username.notBlank}")
    @Size(min = User.USERNAME_MIN, max = User.USERNAME_MAX, message = "{register.username.size}")
    String username,
    @NotBlank(message = "{admin.user.email.notBlank}")
    @Email(message = "{admin.user.email.invalid}")
    @Size(max = User.EMAIL_MAX, message = "{admin.user.email.size}")
    String email,
    @NotBlank(message = "{profile.fullname.notBlank}")
    @Size(min = User.FULLNAME_MIN, max = User.FULLNAME_MAX, message = "{profile.fullname.size}")
    String fullname,
    @Pattern(regexp = User.PHONE_REGEX, message = "{register.phone.invalid}")
    String phone
) {}
