package com.forum.shared.event;

public record CommentEvent(Long commentId, EventAction action, Long actorId) {}
