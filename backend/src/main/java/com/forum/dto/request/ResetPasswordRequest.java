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
public class ResetPasswordRequest {
    @NotBlank(message = "{resetPassword.token.notBlank}")
    @Pattern(regexp = "^[a-zA-Z0-9_-]+$", message = "{resetPassword.token.invalid}")
    @Size(max = 500, message = "{resetPassword.token.tooLong}")
    private String token;

    @NotBlank(message = "{resetPassword.newPassword.notBlank}")
    @Size(min = 8, message = "{resetPassword.newPassword.size}")
    // Pattern: at least one uppercase, one lowercase, one digit
    @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,}$", message = "{resetPassword.newPassword.weak}")
    private String newPassword;

    @NotBlank(message = "{resetPassword.confirmPassword.notBlank}")
    @Size(min = 8, message = "{resetPassword.confirmPassword.size}")
    private String confirmPassword;
}
