package com.forum.admin;

import com.forum.user.UserRole;
import jakarta.validation.constraints.NotNull;

public record AdminUpdateUserRoleRequest(
    @NotNull
    UserRole role
) {}
