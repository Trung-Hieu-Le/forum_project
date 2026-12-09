package com.forum.user;

import jakarta.validation.constraints.Pattern;

public record UpdateUserSettingsRequest(
    @Pattern(regexp = "^(en|vi|ja)$", message = "{settings.language.invalid}")
    String preferredLanguage
) {}
