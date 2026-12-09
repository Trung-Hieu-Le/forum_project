package com.forum.user;
import lombok.Builder;

@Builder(toBuilder = true)
public record AvatarUploadResponse(
    String avatar
) {}
