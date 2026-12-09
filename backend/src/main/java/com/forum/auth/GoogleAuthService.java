package com.forum.auth;

import com.forum.shared.error.AuthException;
import com.forum.user.User;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Maps a Google identity to a forum account. Signature, issuer, audience, expiry, state, nonce and PKCE are
 * verified by Spring Security before this is called; here only the account rules apply.
 */
@Service
class GoogleAuthService {

    private final UserRepository userRepository;
    private static final int SUFFIX_LENGTH = 5;

    private final PasswordEncoder passwordEncoder;
    private final SessionService sessionService;

    public GoogleAuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                             SessionService sessionService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.sessionService = sessionService;
    }

    @Transactional
    public AuthSession login(GoogleProfile profile) {
        String sub = profile.subject();
        String email = profile.email();
        if (sub == null || email == null || !profile.emailVerified()) {
            throw new AuthException("googleLogin.invalid");
        }

        User user = userRepository.findByGoogleId(sub)
            .or(() -> linkableLocalAccount(email))
            .orElseGet(() -> createUser(sub, email, profile.name()));

        if (user.isDeleted()) {
            throw new AuthException("auth.deleted");
        }

        if (user.getGoogleId() == null) {
            user.setGoogleId(sub);
            userRepository.save(user);
        }

        return sessionService.start(user);
    }

    /**
     * An existing local account may be linked by email only if that email was verified by its owner.
     * Otherwise whoever registered first with a victim's address (and set a password) would keep access
     * after the victim signs in with Google. A conflicting unverified account is refused, not taken over.
     */
    private Optional<User> linkableLocalAccount(String email) {
        return userRepository.findByEmail(email).map(existing -> {
            if (!Boolean.TRUE.equals(existing.getEmailVerified())) {
                throw new AuthException("googleLogin.emailNotVerifiedLocally");
            }
            return existing;
        });
    }

    private User createUser(String sub, String email, String name) {
        User user = new User(
            uniqueUsername(email),
            email,
            // Unusable random password: Google accounts sign in via Google or reset-password.
            passwordEncoder.encode(UUID.randomUUID().toString()),
            UserRole.USER);
        user.setFullname(name == null || name.isBlank() ? user.getUsername() : truncate(name, User.FULLNAME_MAX));
        user.setGoogleId(sub);
        user.setEmailVerified(true);
        user.setTokenVersion(0L);
        return userRepository.save(user);
    }

    private String uniqueUsername(String email) {
        String base = email.substring(0, email.indexOf('@')).replaceAll("[^A-Za-z0-9_.-]", "");
        if (base.length() < User.USERNAME_MIN) {
            base = "user" + base;
        }
        String candidate = truncate(base, User.USERNAME_MAX);
        // On a clash keep room for a random suffix inside the column length.
        String stem = truncate(base, User.USERNAME_MAX - SUFFIX_LENGTH);
        while (userRepository.existsByUsername(candidate)) {
            candidate = stem + UUID.randomUUID().toString().substring(0, SUFFIX_LENGTH);
        }
        return candidate;
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
