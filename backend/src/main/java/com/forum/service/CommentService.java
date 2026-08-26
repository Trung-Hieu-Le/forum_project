package com.forum.service;

import com.forum.dto.request.CommentCreateRequest;
import com.forum.dto.response.CommentResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface CommentService {
    Page<CommentResponse> getCommentsByThread(Long threadId, Pageable pageable, Long userId);
    CommentResponse createComment(Long threadId, CommentCreateRequest request, Long userId);
    CommentResponse updateComment(Long id, String body, Long userId);
    void deleteComment(Long id, Long userId);
    CommentResponse toggleCommentVisibility(Long id, Long userId);
}
