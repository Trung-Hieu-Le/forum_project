package com.forum.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class LoginRequest {
    @NotBlank(message = "{login.username.notBlank}")
    @Size(min = 3, max = 20, message = "{login.username.size}")
    private String username;
    
    @NotBlank(message = "{login.password.notBlank}")
    @Size(min = 6, message = "{login.password.size}")
    private String password;
}
