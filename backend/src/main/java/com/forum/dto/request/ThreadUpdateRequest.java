package com.forum.dto.request;

import com.forum.enums.Visibility;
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
public class ThreadUpdateRequest {
    @NotBlank(message = "{thread.title.notBlank}")
    @Size(min = 3, max = 255, message = "{thread.title.size}")
    private String title;

    @NotBlank(message = "{thread.body.notBlank}")
    @Size(min = 10, max = 50000, message = "{thread.body.size}")
    private String body;

    @Builder.Default
    private Visibility visibility = Visibility.PUBLIC;
}
