package com.forum.profile;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.forum.user.UserRole;
import lombok.Builder;

import java.time.Instant;

/** A user's public profile. Never email or phone. Counts are absent while the profile is restricted. */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Builder(toBuilder = true)
public record ProfileResponse(
    Long id,
    String username,
    String fullname,
    String avatar,
    UserRole role,
    Instant joinedAt,
    ProfileStatus status,
    Long threadCount,
    Long commentCount,
    Long followerCount,
    Long followingCount,
    Boolean followedByMe
) {}
