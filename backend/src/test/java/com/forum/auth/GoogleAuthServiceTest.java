package com.forum.auth;

import com.forum.shared.error.AuthException;
import com.forum.user.User;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GoogleAuthServiceTest {

    @Mock UserRepository userRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock SessionService sessionService;
    @InjectMocks GoogleAuthService service;

    private static GoogleProfile profile(String sub, boolean emailVerified) {
        return new GoogleProfile(sub, "victim@example.com", emailVerified, "Victim");
    }

    private static User localUser(boolean emailVerified) {
        User user = new User("victim", "victim@example.com", "attacker-chosen-hash", UserRole.USER);
        user.setId(7L);
        user.setEmailVerified(emailVerified);
        user.setTokenVersion(0L);
        return user;
    }

    @Test
    void refusesToLinkGoogleToLocalAccountWithUnverifiedEmail() {
        when(userRepository.findByGoogleId("g-1")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("victim@example.com")).thenReturn(Optional.of(localUser(false)));

        assertThatThrownBy(() -> service.login(profile("g-1", true)))
            .isInstanceOf(AuthException.class)
            .hasMessage("googleLogin.emailNotVerifiedLocally");
        verify(userRepository, never()).save(any());
    }

    @Test
    void linksGoogleToLocalAccountWithVerifiedEmail() {
        User existing = localUser(true);
        when(userRepository.findByGoogleId("g-2")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("victim@example.com")).thenReturn(Optional.of(existing));

        service.login(profile("g-2", true));

        assertThat(existing.getGoogleId()).isEqualTo("g-2");
        verify(userRepository).save(existing);
        verify(sessionService).start(existing);
    }

    @Test
    void rejectsIdentityWhoseEmailGoogleDidNotVerify() {
        assertThatThrownBy(() -> service.login(profile("g-3", false)))
            .isInstanceOf(AuthException.class)
            .hasMessage("googleLogin.invalid");
        verify(userRepository, never()).save(any());
    }

    @Test
    void createsVerifiedAccountForNewGoogleUser() {
        when(userRepository.findByGoogleId("g-4")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("victim@example.com")).thenReturn(Optional.empty());
        when(userRepository.existsByUsername(any())).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("unusable");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        service.login(profile("g-4", true));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getGoogleId()).isEqualTo("g-4");
        assertThat(saved.getValue().getEmailVerified()).isTrue();
        assertThat(saved.getValue().getRole()).isEqualTo(UserRole.USER);
    }

    @Test
    void refusesDeletedAccount() {
        User disabled = localUser(true);
        disabled.setGoogleId("g-5");
        disabled.setEnabled(false);
        disabled.setDeletedAt(java.time.Instant.now());
        when(userRepository.findByGoogleId("g-5")).thenReturn(Optional.of(disabled));

        assertThatThrownBy(() -> service.login(profile("g-5", true)))
            .isInstanceOf(AuthException.class)
            .hasMessage("auth.deleted");
        verify(sessionService, never()).start(any());
    }
}
