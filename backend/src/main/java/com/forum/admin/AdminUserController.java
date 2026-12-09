package com.forum.admin;

import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.security.SecurityUtils;
import com.forum.shared.web.ApiResponse;
import com.forum.shared.web.PageableFactory;
import com.forum.shared.web.PaginationConstants;
import com.forum.user.UserResponse;
import com.forum.user.UserRole;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
class AdminUserController {

    private final AdminUserService adminUserService;
    private final MessageUtil messageUtil;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse> listUsers(
        @RequestParam(required = false) UserRole role,
        @RequestParam(required = false) String keyword,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size
    ) {
        Pageable pageable = PageableFactory.of(page, size);
        Page<UserResponse> users = adminUserService.listUsers(role, keyword, pageable);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.users.list.success", null),
            users
        ));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse> getUser(@PathVariable Long id) {
        UserResponse user = adminUserService.getUser(id);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.users.get.success", null),
            user
        ));
    }

    @PatchMapping("/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse> updateRole(
        @PathVariable Long id,
        @Valid @RequestBody AdminUpdateUserRoleRequest request
    ) {
        Long actorId = SecurityUtils.getCurrentUserId();
        UserResponse user = adminUserService.updateRole(id, request, actorId);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.users.role.updated", null),
            user
        ));
    }

    @PatchMapping("/{id}/enabled")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse> toggleEnabled(
        @PathVariable Long id,
        @Valid @RequestBody AdminToggleUserEnabledRequest request
    ) {
        Long actorId = SecurityUtils.getCurrentUserId();
        UserResponse user = adminUserService.toggleEnabled(id, request, actorId);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.users.enabled.updated", null),
            user
        ));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse> updateUser(
        @PathVariable Long id,
        @Valid @RequestBody AdminUpdateUserRequest request
    ) {
        UserResponse user = adminUserService.updateUser(id, request, SecurityUtils.getCurrentUserId());
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.users.updated", null),
            user
        ));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse> deleteUser(@PathVariable Long id) {
        adminUserService.deleteUser(id, SecurityUtils.getCurrentUserId());
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.users.deleted", null),
            null
        ));
    }
}
