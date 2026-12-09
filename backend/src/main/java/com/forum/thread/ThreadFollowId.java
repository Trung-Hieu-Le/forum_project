package com.forum.thread;

import java.io.Serializable;

public record ThreadFollowId(Long followerId, Long threadId) implements Serializable {}
