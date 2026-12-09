package com.forum.shared.event;

public record ThreadEvent(Long threadId, EventAction action, Long actorId) {}
