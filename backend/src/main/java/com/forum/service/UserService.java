package com.forum.service;

import com.forum.dto.request.ChangePasswordRequest;
import com.forum.dto.request.LoginRequest;
import com.forum.dto.request.RegisterRequest;
import com.forum.dto.request.UpdateUserProfileRequest;
import com.forum.dto.response.AuthResponse;
import com.forum.dto.response.UserResponse;
import com.forum.entity.User;

public interface UserService {
    AuthResponse authenticate(LoginRequest loginRequest);
    void registerUser(RegisterRequest registerRequest);
    String initiatePasswordReset(String email);
    void resetPassword(String token, String newPassword, String confirmPassword);
    void changePassword(ChangePasswordRequest changePasswordRequest);
    UserResponse getCurrentUser();
    User getCurrentUserEntity();
    String refreshToken(String expiredToken);
    UserResponse updateProfile(UpdateUserProfileRequest request);
}
