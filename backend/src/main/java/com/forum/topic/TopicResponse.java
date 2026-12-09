package com.forum.topic;
import lombok.Builder;

@Builder(toBuilder = true)
public record TopicResponse(
    Long id,
    String name,
    String description,
    String icon,
    Integer threadCount,
    Integer commentCount
) {}
