package com.forum.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ChangePasswordRequest {
    @NotBlank(message = "{changePassword.currentPassword.notBlank}")
    private String currentPassword;

    @NotBlank(message = "{changePassword.newPassword.notBlank}")
    @Size(min = 8, message = "{changePassword.newPassword.size}")
    // Pattern: at least one uppercase, one lowercase, one digit
    @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,}$", message = "{changePassword.newPassword.weak}")
    private String newPassword;

    @NotBlank(message = "{changePassword.confirmPassword.notBlank}")
    @Size(min = 8, message = "{changePassword.confirmPassword.size}")
    private String confirmPassword;
}
