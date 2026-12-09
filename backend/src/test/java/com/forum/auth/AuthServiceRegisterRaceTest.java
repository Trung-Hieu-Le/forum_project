package com.forum.auth;

import com.forum.shared.error.DuplicateResourceException;
import com.forum.user.User;
import com.forum.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.sql.SQLIntegrityConstraintViolationException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** Two registrations can both pass the exists checks; the unique constraint must still end as a 409, not a 500. */
@ExtendWith(MockitoExtension.class)
class AuthServiceRegisterRaceTest {

    @Mock AuthenticationManager authenticationManager;
    @Mock UserRepository userRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock SessionService sessionService;
    @Mock PasswordResetNotifier passwordResetNotifier;
    @Mock EmailVerificationService emailVerificationService;

    AuthService service;
    final RegisterRequest request =
        new RegisterRequest("newuser", "new@example.com", "New User", "", "Str0ng-Passw0rd!", "Str0ng-Passw0rd!");

    @Mock LoginAttemptTracker loginAttempts;

    @BeforeEach
    void setUp() {
        service = new AuthService(authenticationManager, userRepository, passwordEncoder, sessionService,
            passwordResetNotifier, emailVerificationService, loginAttempts);
        org.mockito.Mockito.lenient().when(passwordEncoder.encode(any())).thenReturn("hash");
    }

    private void insertFailsWith(String mysqlMessage) {
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException(
            "could not execute statement", new SQLIntegrityConstraintViolationException(mysqlMessage)));
    }

    @Test
    void duplicateEmailRaceBecomesConflict() {
        insertFailsWith("Duplicate entry 'new@example.com' for key 'users.uk_users_email'");

        assertThatThrownBy(() -> service.registerUser(request))
            .isInstanceOf(DuplicateResourceException.class)
            .hasMessage("register.email.exists");
    }

    @Test
    void duplicateUsernameRaceBecomesConflict() {
        insertFailsWith("Duplicate entry 'newuser' for key 'users.uk_users_username'");

        assertThatThrownBy(() -> service.registerUser(request))
            .isInstanceOf(DuplicateResourceException.class)
            .hasMessage("register.username.exists");
    }

    @Test
    void otherIntegrityFailuresAreNotHiddenAsDuplicates() {
        insertFailsWith("Cannot add or update a child row: a foreign key constraint fails");

        assertThatThrownBy(() -> service.registerUser(request))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void lockedAccountIsRefusedBeforeAnyPasswordCheck() {
        when(loginAttempts.isLocked("victim")).thenReturn(true);

        assertThatThrownBy(() -> service.authenticate(new LoginRequest("victim", "right-password")))
            .isInstanceOf(com.forum.shared.error.TooManyRequestsException.class)
            .hasMessage("auth.locked");
        org.mockito.Mockito.verifyNoInteractions(authenticationManager);
    }

    @Test
    void wrongPasswordIsCountedAgainstTheAccount() {
        when(authenticationManager.authenticate(any()))
            .thenThrow(new org.springframework.security.authentication.BadCredentialsException("bad"));

        assertThatThrownBy(() -> service.authenticate(new LoginRequest("victim", "wrong")))
            .isInstanceOf(com.forum.shared.error.AuthException.class);
        org.mockito.Mockito.verify(loginAttempts).recordFailure("victim");
    }
}
