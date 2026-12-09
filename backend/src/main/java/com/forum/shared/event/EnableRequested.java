package com.forum.shared.event;

/** Published when a disabled user asks to be re-enabled; the notification module tells the admin who disabled them. */
public record EnableRequested(Long userId) {}
