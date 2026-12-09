package com.forum.profile;

import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.security.SecurityUtils;
import com.forum.shared.web.ApiResponse;
import com.forum.shared.web.PageableFactory;
import com.forum.shared.web.PaginationConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Public profiles: visible to any signed-in user. Threads of a user: {@code GET /api/threads/user/{id}}. */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
class ProfileController {

    private final ProfileService profileService;
    private final MessageUtil messageUtil;

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse> getProfile(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("profile.fetch.success", null),
            profileService.getProfile(id, SecurityUtils.getCurrentUserId())));
    }

    @GetMapping("/{id}/comments")
    public ResponseEntity<ApiResponse> getComments(
        @PathVariable Long id,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size
    ) {
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("profile.fetch.success", null),
            profileService.getComments(id, SecurityUtils.getCurrentUserId(), PageableFactory.of(page, size))));
    }
}
