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
public class UpdateUserProfileRequest {
    @NotBlank(message = "{profile.fullname.notBlank}")
    @Size(min = 2, max = 100, message = "{profile.fullname.size}")
    private String fullname;

    @Pattern(regexp = "^[+]?[0-9]{7,15}$|^$", message = "{register.phone.invalid}")
    private String phone;

    private String avatar;
}
