package com.forum.user;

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
            // The author's role is shown next to their content and lets clients hide actions a lower role cannot use.
            .role(user.getRole())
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
            .enabled(user.getEnabled())
            .emailVerified(user.getEmailVerified())
            .preferredLanguage(user.getPreferredLanguage())
            .selfDisabled(user.isSelfDisabled())
            .enableRequestedAt(user.getEnableRequestedAt())
            .build();
    }
}
