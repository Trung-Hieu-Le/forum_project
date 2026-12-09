package com.forum.user;

import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.web.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
class AccountController {

    private final AccountService accountService;
    private final MessageUtil messageUtil;

    @PostMapping("/disable")
    public ResponseEntity<ApiResponse> disable() {
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("account.disable.success", null), accountService.disable()));
    }

    @PostMapping("/enable")
    public ResponseEntity<ApiResponse> enable() {
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("account.enable.success", null), accountService.enable()));
    }

    @PostMapping("/enable-request")
    public ResponseEntity<ApiResponse> requestEnable() {
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("account.enableRequest.success", null), accountService.requestEnable()));
    }
}
