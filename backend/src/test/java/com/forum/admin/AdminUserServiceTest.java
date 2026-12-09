package com.forum.admin;

import com.forum.auth.SessionService;
import com.forum.moderation.ModerationAction;
import com.forum.moderation.ModerationLogService;
import com.forum.moderation.ModerationTargetType;
import com.forum.shared.error.DuplicateResourceException;
import com.forum.shared.error.ForbiddenException;
import com.forum.shared.error.ResourceNotFoundException;
import com.forum.user.User;
import com.forum.user.UserMapper;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private UserMapper userMapper;
    @Mock
    private ModerationLogService moderationLogService;
    @Mock
    private SessionService sessionService;
    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private AdminUserService adminUserService;

    private User targetUser;

    @BeforeEach
    void setUp() {
        targetUser = new User("user", "user@forum.com", "secret", UserRole.USER);
        targetUser.setId(2L);
        targetUser.setEnabled(true);
        targetUser.setTokenVersion(0L);
    }

    @Test
    void updateRole_blocksSelfChange() {
        AdminUpdateUserRoleRequest request = new AdminUpdateUserRoleRequest(UserRole.MODERATOR);

        assertThatThrownBy(() -> adminUserService.updateRole(1L, request, 1L))
            .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void updateRole_changesRoleAndLogs() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(targetUser));
        when(userRepository.save(targetUser)).thenReturn(targetUser);

        AdminUpdateUserRoleRequest request = new AdminUpdateUserRoleRequest(UserRole.MODERATOR);

        adminUserService.updateRole(2L, request, 1L);

        assertThat(targetUser.getRole()).isEqualTo(UserRole.MODERATOR);
        verify(moderationLogService).log(
            eq(1L),
            eq(ModerationAction.CHANGE_USER_ROLE),
            eq(ModerationTargetType.USER),
            eq(2L),
            eq("from=USER,to=MODERATOR")
        );
    }

    @Test
    void updateRole_neverDemotesAnAdmin() {
        targetUser.setRole(UserRole.ADMIN);
        when(userRepository.findById(2L)).thenReturn(Optional.of(targetUser));

        AdminUpdateUserRoleRequest request = new AdminUpdateUserRoleRequest(UserRole.USER);

        assertThatThrownBy(() -> adminUserService.updateRole(2L, request, 1L))
            .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void toggleEnabled_neverDisablesAnAdmin() {
        targetUser.setRole(UserRole.ADMIN);
        when(userRepository.findById(2L)).thenReturn(Optional.of(targetUser));

        assertThatThrownBy(() -> adminUserService.toggleEnabled(2L, new AdminToggleUserEnabledRequest(false), 1L))
            .isInstanceOf(ForbiddenException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void toggleEnabled_enableClearsDisableStateAndPendingRequest() {
        targetUser.setEnabled(false);
        targetUser.setDisabledAt(java.time.Instant.now());
        targetUser.setEnableRequestedAt(java.time.Instant.now());
        when(userRepository.findById(2L)).thenReturn(Optional.of(targetUser));

        adminUserService.toggleEnabled(2L, new AdminToggleUserEnabledRequest(true), 1L);

        assertThat(targetUser.getEnabled()).isTrue();
        assertThat(targetUser.getDisabledBy()).isNull();
        assertThat(targetUser.getDisabledAt()).isNull();
        assertThat(targetUser.getEnableRequestedAt()).isNull();
    }

    @Test
    void toggleEnabled_endsAllSessionsWhenDisabled() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(targetUser));
        when(userRepository.save(targetUser)).thenReturn(targetUser);

        AdminToggleUserEnabledRequest request = new AdminToggleUserEnabledRequest(false);

        adminUserService.toggleEnabled(2L, request, 1L);

        assertThat(targetUser.getEnabled()).isFalse();
        verify(sessionService).endAll(targetUser);
    }

    @Test
    void toggleEnabled_keepsSessionsWhenEnabled() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(targetUser));
        when(userRepository.save(targetUser)).thenReturn(targetUser);

        AdminToggleUserEnabledRequest request = new AdminToggleUserEnabledRequest(true);

        adminUserService.toggleEnabled(2L, request, 1L);

        verify(sessionService, never()).endAll(any());
    }

    @Test
    void updateUser_savesTrimmedFieldsAndLogs() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(targetUser));
        when(userRepository.save(targetUser)).thenReturn(targetUser);

        adminUserService.updateUser(2L,
            new AdminUpdateUserRequest(" newname ", "new@forum.com", " New Name ", ""), 1L);

        assertThat(targetUser.getUsername()).isEqualTo("newname");
        assertThat(targetUser.getEmail()).isEqualTo("new@forum.com");
        assertThat(targetUser.getFullname()).isEqualTo("New Name");
        assertThat(targetUser.getPhone()).isNull();
        verify(moderationLogService).log(eq(1L), eq(ModerationAction.UPDATE_USER),
            eq(ModerationTargetType.USER), eq(2L), any());
    }

    @Test
    void updateUser_rejectsTakenUsernameOrEmail() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(targetUser));
        when(userRepository.existsByUsernameAndIdNot("taken", 2L)).thenReturn(true);

        assertThatThrownBy(() -> adminUserService.updateUser(2L,
            new AdminUpdateUserRequest("taken", "a@forum.com", "Name", null), 1L))
            .isInstanceOf(DuplicateResourceException.class);

        when(userRepository.existsByEmailAndIdNot("b@forum.com", 2L)).thenReturn(true);
        assertThatThrownBy(() -> adminUserService.updateUser(2L,
            new AdminUpdateUserRequest("free", "b@forum.com", "Name", null), 1L))
            .isInstanceOf(DuplicateResourceException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void deleteUser_blocksSelfAndAnyAdmin() {
        assertThatThrownBy(() -> adminUserService.deleteUser(1L, 1L)).isInstanceOf(ForbiddenException.class);

        targetUser.setRole(UserRole.ADMIN);
        when(userRepository.findById(2L)).thenReturn(Optional.of(targetUser));
        assertThatThrownBy(() -> adminUserService.deleteUser(2L, 1L)).isInstanceOf(ForbiddenException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void deleteUser_anonymisesAccountAndEndsSessions() {
        targetUser.setGoogleId("g-1");
        targetUser.setPhone("+84123456789");
        when(userRepository.findById(2L)).thenReturn(Optional.of(targetUser));
        when(passwordEncoder.encode(any())).thenReturn("{argon2}hash");

        adminUserService.deleteUser(2L, 1L);

        assertThat(targetUser.getUsername()).isEqualTo("deleted-2");
        assertThat(targetUser.getEmail()).isEqualTo("deleted-2@deleted.invalid");
        assertThat(targetUser.getGoogleId()).isNull();
        assertThat(targetUser.getPhone()).isNull();
        assertThat(targetUser.getEnabled()).isFalse();
        assertThat(targetUser.getDeletedAt()).isNotNull();
        verify(sessionService).endAll(targetUser);
        verify(moderationLogService).log(eq(1L), eq(ModerationAction.DELETE_USER),
            eq(ModerationTargetType.USER), eq(2L), any());
    }

    @Test
    void deletedUserIsTreatedAsNotFound() {
        targetUser.setDeletedAt(java.time.Instant.now());
        when(userRepository.findById(2L)).thenReturn(Optional.of(targetUser));

        assertThatThrownBy(() -> adminUserService.getUser(2L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
