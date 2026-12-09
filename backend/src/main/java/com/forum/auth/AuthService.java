package com.forum.auth;

import java.time.Duration;
import com.forum.shared.error.AuthException;
import com.forum.shared.error.DuplicateResourceException;
import com.forum.shared.error.ForbiddenException;
import com.forum.shared.error.InvalidTokenException;
import com.forum.shared.error.TooManyRequestsException;
import com.forum.shared.error.UserNotFoundException;
import com.forum.shared.error.ValidationException;
import com.forum.shared.security.CustomUserDetails;
import com.forum.shared.security.SecurityUtils;
import com.forum.user.User;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessionService;
    private final PasswordResetNotifier passwordResetNotifier;
    private final EmailVerificationService emailVerificationService;
    private final LoginAttemptTracker loginAttempts;

    public AuthService(AuthenticationManager authenticationManager,
                       UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       SessionService sessionService,
                       PasswordResetNotifier passwordResetNotifier,
                       EmailVerificationService emailVerificationService,
                       LoginAttemptTracker loginAttempts) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.sessionService = sessionService;
        this.passwordResetNotifier = passwordResetNotifier;
        this.emailVerificationService = emailVerificationService;
        this.loginAttempts = loginAttempts;
    }

    @Transactional
    public AuthSession authenticate(LoginRequest loginRequest) {
        String username = loginRequest.username();
        if (loginAttempts.isLocked(username)) {
            throw new TooManyRequestsException("auth.locked");
        }
        try {
            Authentication auth = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            loginRequest.username(),
                            loginRequest.password()));

            CustomUserDetails userDetails = (CustomUserDetails) auth.getPrincipal();
            User user = userRepository.findById(userDetails.getId())
                    .orElseThrow(() -> new UserNotFoundException("auth.userNotFound"));

            if (user.isDeleted()) {
                throw new AuthException("auth.deleted");
            }

            if (emailVerificationService.isVerificationRequired()
                    && !Boolean.TRUE.equals(user.getEmailVerified())) {
                throw new ForbiddenException("auth.emailNotVerified");
            }

            AuthSession session = sessionService.start(user);
            loginAttempts.clear(username);
            return session;
        } catch (DisabledException e) {
            throw new AuthException("auth.deleted");
        } catch (BadCredentialsException e) {
            loginAttempts.recordFailure(username);
            throw new AuthException("auth.invalid");
        } catch (AuthenticationException e) {
            throw new AuthException("auth.failed");
        }
    }

    @Transactional
    public void registerUser(RegisterRequest registerRequest) {
        if (!registerRequest.password().equals(registerRequest.confirmPassword())) {
            throw new ValidationException("register.passwordsNotMatch");
        }
        if (userRepository.existsByUsername(registerRequest.username())) {
            throw new DuplicateResourceException("register.username.exists");
        }
        if (userRepository.existsByEmail(registerRequest.email())) {
            throw new DuplicateResourceException("register.email.exists");
        }

        User user = new User(
                registerRequest.username(),
                registerRequest.email(),
                passwordEncoder.encode(registerRequest.password()),
                UserRole.USER);
        user.setFullname(registerRequest.fullname());
        user.setPhone(registerRequest.phone());
        user.setTokenVersion(0L);
        boolean needsVerification = emailVerificationService.isVerificationRequired();
        user.setEmailVerified(!needsVerification);
        try {
            // Flush now: two simultaneous registrations pass the exists checks above, the database decides.
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw duplicateFrom(e);
        }

        if (needsVerification) {
            emailVerificationService.sendVerification(user);
        }
    }

    /** Maps the unique constraint that fired to the same error the exists checks give; anything else is a real fault. */
    private static RuntimeException duplicateFrom(DataIntegrityViolationException e) {
        String cause = String.valueOf(NestedExceptionUtils.getMostSpecificCause(e).getMessage());
        if (cause.contains("uk_users_email")) {
            return new DuplicateResourceException("register.email.exists");
        }
        if (cause.contains("uk_users_username")) {
            return new DuplicateResourceException("register.username.exists");
        }
        return e;
    }

    @Transactional
    public void initiatePasswordReset(String email) {
        Optional<User> userOpt = userRepository.findByEmail(email);
        if (userOpt.isEmpty()) {
            log.debug("Password reset requested for unknown email");
            return;
        }

        User user = userOpt.get();
        String rawToken = UUID.randomUUID().toString();
        user.setResetToken(TokenHashUtil.sha256(rawToken));
        user.setResetTokenExpiration(Instant.now().plus(Duration.ofHours(1)));
        userRepository.save(user);

        passwordResetNotifier.sendResetLink(email, rawToken);
        log.info("Password reset initiated for user id={}", user.getId());
    }

    @Transactional
    public void resetPassword(String token, String newPassword, String confirmPassword) {
        if (!newPassword.equals(confirmPassword)) {
            throw new ValidationException("resetPassword.passwordsNotMatch");
        }

        String tokenHash = TokenHashUtil.sha256(token);
        User user = userRepository.findByResetToken(tokenHash)
                .orElseThrow(() -> new InvalidTokenException("resetPassword.invalidToken"));

        if (user.getResetTokenExpiration() == null || user.getResetTokenExpiration().isBefore(Instant.now())) {
            throw new InvalidTokenException("resetPassword.tokenExpired");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setResetToken(null);
        user.setResetTokenExpiration(null);
        user.setEmailVerified(true);
        userRepository.save(user);
        sessionService.endAll(user);
    }

    @Transactional
    public void changePassword(ChangePasswordRequest changePasswordRequest) {
        User currentUser = userRepository.findById(SecurityUtils.getCurrentUserId())
                .orElseThrow(() -> new UserNotFoundException("user.notFound"));

        if (!passwordEncoder.matches(changePasswordRequest.currentPassword(), currentUser.getPassword())) {
            throw new AuthException("changePassword.currentPassword.invalid");
        }

        if (!changePasswordRequest.newPassword().equals(changePasswordRequest.confirmPassword())) {
            throw new ValidationException("changePassword.passwordsNotMatch");
        }

        currentUser.setPassword(passwordEncoder.encode(changePasswordRequest.newPassword()));
        userRepository.save(currentUser);
        sessionService.endAll(currentUser);
    }
}
