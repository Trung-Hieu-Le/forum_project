package com.forum.admin;

import jakarta.validation.constraints.NotNull;

public record AdminToggleUserEnabledRequest(
    @NotNull
    Boolean enabled
) {}
