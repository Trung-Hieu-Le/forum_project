package com.forum.admin;

import com.forum.thread.ThreadStatus;
import jakarta.validation.constraints.NotNull;

public record AdminUpdateThreadStatusRequest(
    @NotNull
    ThreadStatus status
) {}
