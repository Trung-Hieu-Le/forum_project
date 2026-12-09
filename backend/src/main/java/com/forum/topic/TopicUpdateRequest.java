package com.forum.topic;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TopicUpdateRequest(
    @NotBlank(message = "{topic.name.notBlank}")
    @Size(max = Topic.NAME_MAX, message = "{topic.name.size}")
    String name,
    @Size(max = Topic.DESCRIPTION_MAX, message = "{topic.description.size}")
    String description,
    @Size(max = Topic.ICON_MAX, message = "{topic.icon.size}")
    String icon
) {}
