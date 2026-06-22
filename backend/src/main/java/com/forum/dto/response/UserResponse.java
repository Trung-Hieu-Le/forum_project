package com.forum.dto.response;

import com.forum.enums.UserRole;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UserResponse {
    private Long id;
    private String username;
    private String email;
    private String fullname;
    private String phone;
    private String avatar;
    private UserRole role;
}
