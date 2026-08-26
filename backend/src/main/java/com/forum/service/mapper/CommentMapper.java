package com.forum.service.mapper;

import com.forum.dto.response.CommentResponse;
import com.forum.dto.response.UserResponse;
import com.forum.entity.Comment;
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
            .build();
    }

    public List<CommentResponse> toResponseList(List<Comment> comments) {
        return comments.stream()
            .map(this::toResponse)
            .collect(Collectors.toList());
    }
}
