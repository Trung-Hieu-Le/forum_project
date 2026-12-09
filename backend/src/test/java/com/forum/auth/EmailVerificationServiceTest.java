package com.forum.auth;

import java.time.Duration;
import com.forum.shared.error.InvalidTokenException;
import com.forum.support.TestProperties;
import com.forum.user.User;
import com.forum.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceTest {

    @Mock UserRepository userRepository;
    @Mock EmailVerificationNotifier notifier;

    EmailVerificationService service;

    @BeforeEach
    void setUp() {
        service = new EmailVerificationService(userRepository, notifier, TestProperties.app());
    }

    private User unverifiedUser() {
        User u = new User();
        u.setId(1L);
        u.setEmail("a@b.com");
        u.setEmailVerified(false);
        return u;
    }

    @Test
    void sendVerification_storesHashedTokenAndMailsRawToken() {
        User user = unverifiedUser();
        service.sendVerification(user);

        ArgumentCaptor<String> raw = ArgumentCaptor.forClass(String.class);
        verify(notifier).sendVerificationLink(eq("a@b.com"), raw.capture());
        assertEquals(TokenHashUtil.sha256(raw.getValue()), user.getEmailVerificationToken());
        assertTrue(user.getEmailVerificationExpiration().isAfter(Instant.now()));
    }

    @Test
    void sendVerification_swallowsMailFailure() {
        doThrow(new IllegalStateException("smtp down")).when(notifier).sendVerificationLink(anyString(), anyString());
        assertDoesNotThrow(() -> service.sendVerification(unverifiedUser()));
    }

    @Test
    void verify_marksUserVerifiedAndClearsToken() {
        User user = unverifiedUser();
        user.setEmailVerificationToken(TokenHashUtil.sha256("tok"));
        user.setEmailVerificationExpiration(Instant.now().plus(Duration.ofHours(1)));
        when(userRepository.findByEmailVerificationToken(TokenHashUtil.sha256("tok"))).thenReturn(Optional.of(user));

        service.verify("tok");

        assertTrue(user.getEmailVerified());
        assertNull(user.getEmailVerificationToken());
    }

    @Test
    void verify_rejectsExpiredToken() {
        User user = unverifiedUser();
        user.setEmailVerificationExpiration(Instant.now().minus(Duration.ofMinutes(1)));
        when(userRepository.findByEmailVerificationToken(any())).thenReturn(Optional.of(user));

        assertThrows(InvalidTokenException.class, () -> service.verify("tok"));
        assertFalse(user.getEmailVerified());
    }

    @Test
    void verify_rejectsUnknownToken() {
        when(userRepository.findByEmailVerificationToken(any())).thenReturn(Optional.empty());
        assertThrows(InvalidTokenException.class, () -> service.verify("nope"));
    }

    @Test
    void resend_ignoresVerifiedAndUnknownEmails() {
        User verified = unverifiedUser();
        verified.setEmailVerified(true);
        when(userRepository.findByEmail("a@b.com")).thenReturn(Optional.of(verified));
        when(userRepository.findByEmail("x@y.com")).thenReturn(Optional.empty());

        service.resend("a@b.com");
        service.resend("x@y.com");

        verifyNoInteractions(notifier);
    }
}
