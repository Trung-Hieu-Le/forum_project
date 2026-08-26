package com.forum.controller;

import com.forum.dto.request.*;
import com.forum.dto.response.ApiResponse;
import com.forum.dto.response.AuthResponse;
import com.forum.dto.response.UserResponse;
import com.forum.service.UserService;
import com.forum.util.MessageUtil;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    
    private final UserService userService;
    private final MessageUtil messageUtil;
    
    public AuthController(UserService userService, MessageUtil messageUtil) {
        this.userService = userService;
        this.messageUtil = messageUtil;
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse> login(@Valid @RequestBody LoginRequest loginRequest) {
        AuthResponse authResponse = userService.authenticate(loginRequest);
        Map<String, Object> data = new HashMap<>();
        data.put("token", authResponse.getToken());
        data.put("user", authResponse.getUser());
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("login.success", null), data
        ));
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse> register(@Valid @RequestBody RegisterRequest registerRequest) {
        userService.registerUser(registerRequest);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("register.success", null)
        ));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        userService.initiatePasswordReset(request.getEmail());
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("forgotPassword.success", null)
        ));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        userService.resetPassword(request.getToken(), request.getNewPassword(), request.getConfirmPassword());
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("resetPassword.success", null)
        ));
    }

    @PostMapping("/change-password")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(request);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("changePassword.success", null)
        ));
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse> getCurrentUser() {
        UserResponse user = userService.getCurrentUser();
        Map<String, Object> data = new HashMap<>();
        data.put("user", user);
        return ResponseEntity.ok(ApiResponse.success("Success", data));
    }

    @PostMapping("/logout")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse> logout() {
        userService.invalidateSessions();
        String message = messageUtil.getMessage("logout.success", null);
        return ResponseEntity.ok(ApiResponse.success(message));
    }

    @PostMapping("/refresh-token")
    public ResponseEntity<ApiResponse> refreshToken(@Valid @RequestBody RefreshTokenRequest request) {
        String newToken = userService.refreshToken(request.getToken());
        Map<String, Object> data = new HashMap<>();
        data.put("token", newToken);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("refreshToken.success", null), data
        ));
    }

    @PutMapping("/profile")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse> updateProfile(@Valid @RequestBody UpdateUserProfileRequest request) {
        UserResponse updatedUser = userService.updateProfile(request);
        Map<String, Object> data = new HashMap<>();
        data.put("user", updatedUser);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("profile.updateSuccess", null), data
        ));
    }
}
