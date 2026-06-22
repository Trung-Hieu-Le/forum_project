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
@RequestMapping("/api/home")
public class HomeController {
    
    private final UserService userService;
    private final MessageUtil messageUtil;
    
    public HomeController(UserService userService, MessageUtil messageUtil) {
        this.userService = userService;
        this.messageUtil = messageUtil;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse> getHomeData() {
        try {
            UserResponse user = userService.getCurrentUser();
            String message = messageUtil.getMessage("home.welcome", new Object[]{user.getUsername()});
            
            Map<String, Object> data = new HashMap<>();
            data.put("user", user);
            data.put("message", "Welcome to Forum Home Page");
            
            return ResponseEntity.ok(ApiResponse.success(message, data));
        } catch (Exception e) {
            String errorMessage = messageUtil.resolveErrorMessage(e);
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(errorMessage));
        }
    }
}
