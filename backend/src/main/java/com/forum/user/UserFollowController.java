package com.forum.user;

import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.security.SecurityUtils;
import com.forum.shared.web.ApiResponse;
import com.forum.shared.web.PageableFactory;
import com.forum.shared.web.PaginationConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
class UserFollowController {

    private final UserFollowService followService;
    private final MessageUtil messageUtil;

    @PutMapping("/users/{id}/follow")
    public ResponseEntity<ApiResponse> follow(@PathVariable Long id) {
        followService.follow(id, SecurityUtils.getCurrentUserId());
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("follow.user.followed", null), Map.of("followed", true)));
    }

    @DeleteMapping("/users/{id}/follow")
    public ResponseEntity<ApiResponse> unfollow(@PathVariable Long id) {
        followService.unfollow(id, SecurityUtils.getCurrentUserId());
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("follow.user.unfollowed", null), Map.of("followed", false)));
    }

    @GetMapping("/me/follows/users")
    public ResponseEntity<ApiResponse> followedUsers(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size
    ) {
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("follow.fetch.success", null),
            followService.list(SecurityUtils.getCurrentUserId(), PageableFactory.of(page, size))));
    }
}
