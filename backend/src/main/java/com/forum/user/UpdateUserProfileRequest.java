package com.forum.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateUserProfileRequest(
    @NotBlank(message = "{profile.fullname.notBlank}")
    @Size(min = User.FULLNAME_MIN, max = User.FULLNAME_MAX, message = "{profile.fullname.size}")
    String fullname,
    @Pattern(regexp = User.PHONE_REGEX, message = "{register.phone.invalid}")
    String phone
) {}
