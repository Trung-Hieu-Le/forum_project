package com.forum.dto.request;

import jakarta.validation.constraints.Email;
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
public class RegisterRequest {
    @NotBlank(message = "{register.username.notBlank}")
    @Size(min = 3, max = 20, message = "{register.username.size}")
    private String username;

    @NotBlank(message = "{register.email.notBlank}")
    @Email(message = "{register.email.invalid}")
    private String email;

    @NotBlank(message = "{register.fullname.notBlank}")
    @Size(min = 2, max = 100, message = "{register.fullname.size}")
    private String fullname;

    // Phone: international format (optional), allow +, digits, hyphens, spaces
    @Pattern(regexp = "^[+]?[0-9]{7,15}$|^$", message = "{register.phone.invalid}")
    private String phone;

    @NotBlank(message = "{register.password.notBlank}")
    @Size(min = 8, message = "{register.password.size}")
    // Pattern: at least one uppercase, one lowercase, one digit
    @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,}$", message = "{register.password.weak}")
    private String password;

    @NotBlank(message = "{register.confirmPassword.notBlank}")
    @Size(min = 8, message = "{register.confirmPassword.size}")
    private String confirmPassword;
}
