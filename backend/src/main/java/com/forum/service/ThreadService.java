package com.forum.service;

import com.forum.dto.request.ThreadCreateRequest;
import com.forum.dto.request.ThreadUpdateRequest;
import com.forum.dto.response.ThreadResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ThreadService {
    Page<ThreadResponse> getThreads(Pageable pageable, Long userId);
    Page<ThreadResponse> searchThreads(String keyword, Pageable pageable, Long userId);
    Page<ThreadResponse> getThreadsByTopic(Long topicId, Pageable pageable, Long userId);
    ThreadResponse getThreadById(Long id, Long userId);
    ThreadResponse createThread(ThreadCreateRequest request, Long userId);
    ThreadResponse updateThread(Long id, ThreadUpdateRequest request, Long userId);
    void deleteThread(Long id, Long userId);
    ThreadResponse toggleThreadVisibility(Long id, Long userId);
    Page<ThreadResponse> getUserThreads(Long profileUserId, Pageable pageable, Long callerUserId);
}
