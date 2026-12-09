package com.forum.user;

import java.io.Serializable;

public record UserFollowId(Long followerId, Long followedId) implements Serializable {}
