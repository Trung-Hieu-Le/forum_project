package com.forum.service.mapper;

import com.forum.dto.response.UserResponse;
import com.forum.entity.User;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    public UserResponse toPublicResponse(User user) {
        if (user == null) {
            return null;
        }
        return UserResponse.builder()
            .id(user.getId())
            .username(user.getUsername())
            .fullname(user.getFullname())
            .avatar(user.getAvatar())
            .build();
    }

    public UserResponse toPrivateResponse(User user) {
        if (user == null) {
            return null;
        }
        return UserResponse.builder()
            .id(user.getId())
            .username(user.getUsername())
            .email(user.getEmail())
            .fullname(user.getFullname())
            .phone(user.getPhone())
            .avatar(user.getAvatar())
            .role(user.getRole())
            .build();
    }
}
