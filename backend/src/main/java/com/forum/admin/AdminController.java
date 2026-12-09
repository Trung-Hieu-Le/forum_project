package com.forum.admin;

import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.web.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
class AdminController {

    private final StatisticsService statisticsService;
    private final MessageUtil messageUtil;

    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse> getDashboard() {
        DashboardStatsResponse stats = statisticsService.getDashboardStats();
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.dashboard.success", null),
            stats
        ));
    }
}
