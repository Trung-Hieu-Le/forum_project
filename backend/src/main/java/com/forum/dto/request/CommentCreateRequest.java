package com.forum.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CommentCreateRequest {
    @NotBlank(message = "{comment.body.notBlank}")
    @Size(min = 1, max = 5000, message = "{comment.body.size}")
    private String body;

    private Long parentCommentId;
}
