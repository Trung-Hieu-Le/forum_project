package com.forum.controller;

import com.forum.dto.response.ApiResponse;
import com.forum.dto.response.UserResponse;
import com.forum.service.UserService;
import com.forum.util.MessageUtil;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    
    private final UserService userService;
    private final MessageUtil messageUtil;
    
    public AdminController(UserService userService, MessageUtil messageUtil) {
        this.userService = userService;
        this.messageUtil = messageUtil;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse> getDashboard() {
        try {
            UserResponse user = userService.getCurrentUser();
            String message = messageUtil.getMessage("admin.dashboard.welcome", new Object[]{user.getUsername()});
            
            Map<String, Object> data = new HashMap<>();
            data.put("user", user);
            data.put("message", "Admin Dashboard - Placeholder");
            data.put("stats", Map.of(
                "totalUsers", 0,
                "totalThreads", 0,
                "totalComments", 0
            ));
            
            return ResponseEntity.ok(ApiResponse.success(message, data));
        } catch (Exception e) {
            String errorMessage = messageUtil.resolveErrorMessage(e);
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(errorMessage));
        }
    }
}
