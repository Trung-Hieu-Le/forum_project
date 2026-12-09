package com.forum.comment;

import com.forum.user.UserMapper;
import com.forum.user.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class CommentMapper {

    private final UserMapper userMapper;

    public CommentResponse toResponse(Comment comment) {
        if (comment == null) {
            return null;
        }

        UserResponse createdBy = userMapper.toPublicResponse(comment.getCreatedBy());

        return CommentResponse.builder()
            .id(comment.getId())
            .body(comment.getBody())
            .createdBy(createdBy)
            .createdAt(comment.getCreatedAt())
            .updatedAt(comment.getUpdatedAt())
            .visible(comment.getVisible())
            .hiddenByRole(comment.getHiddenByRole() == null ? null : comment.getHiddenByRole().name())
            .build();
    }

    public List<CommentResponse> toResponseList(List<Comment> comments) {
        return comments.stream()
            .map(this::toResponse)
            .collect(Collectors.toList());
    }
}
