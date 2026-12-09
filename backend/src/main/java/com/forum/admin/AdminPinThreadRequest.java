package com.forum.admin;

import jakarta.validation.constraints.NotNull;

public record AdminPinThreadRequest(@NotNull Boolean pinned) {}
