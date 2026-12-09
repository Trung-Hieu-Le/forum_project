package com.forum.admin;
import lombok.Builder;

@Builder(toBuilder = true)
public record DashboardStatsResponse(
    long totalUsers,
    long totalThreads,
    long activeThreads,
    long lockedThreads,
    long deletedThreads,
    long totalComments,
    long hiddenComments,
    long totalTopics
) {}
