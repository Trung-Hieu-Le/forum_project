package com.forum.user;

import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.web.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
class SettingController {

    private final SettingService settingService;
    private final MessageUtil messageUtil;

    @GetMapping
    public ResponseEntity<ApiResponse> getSettings() {
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("settings.fetch.success", null),
            settingService.getSettings()
        ));
    }

    @PutMapping
    public ResponseEntity<ApiResponse> updateSettings(@Valid @RequestBody UpdateUserSettingsRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("settings.update.success", null),
            settingService.updateSettings(request)
        ));
    }
}
