package com.forum.user;

import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.web.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/home")
class HomeController {
    
    private final UserService userService;
    private final MessageUtil messageUtil;
    
    public HomeController(UserService userService, MessageUtil messageUtil) {
        this.userService = userService;
        this.messageUtil = messageUtil;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse> getHomeData() {
        UserResponse user = userService.getCurrentUser();
        String message = messageUtil.getMessage("home.welcome", new Object[]{user.username()});

        Map<String, Object> data = new HashMap<>();
        data.put("user", user);
        data.put("message", message);

        return ResponseEntity.ok(ApiResponse.success(message, data));
    }
}
