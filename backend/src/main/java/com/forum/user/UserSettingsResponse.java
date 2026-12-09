package com.forum.user;
import lombok.Builder;

@Builder(toBuilder = true)
public record UserSettingsResponse(
    String preferredLanguage
) {}
