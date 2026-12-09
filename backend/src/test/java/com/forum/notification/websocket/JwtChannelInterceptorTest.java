package com.forum.notification.websocket;

import com.forum.auth.JwtUtil;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import com.forum.user.User;
import com.forum.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JwtChannelInterceptorTest {

    private final JwtUtil jwtUtil = mock(JwtUtil.class);
    private final UserRepository users = mock(UserRepository.class);
    private final StompSessions sessions = mock(StompSessions.class);
    private final UserDetailsService userDetails = mock(UserDetailsService.class);
    private final JwtChannelInterceptor interceptor =
        new JwtChannelInterceptor(jwtUtil, users, userDetails, sessions);

    @BeforeEach
    void validToken() {
        when(jwtUtil.validateToken("t")).thenReturn(true);
        when(jwtUtil.getUserIdFromToken("t")).thenReturn(7L);
        when(jwtUtil.extractTokenVersion("t")).thenReturn(0L);
    }

    private Message<byte[]> connect() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer t");
        accessor.setSessionId("s1");
        accessor.setLeaveMutable(true); // as in the real channel, where the interceptor sets the user
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    @Test
    void deletedUserCannotConnect() {
        User banned = new User();
        banned.setEnabled(false);
        banned.setDeletedAt(java.time.Instant.now());
        banned.setTokenVersion(0L);
        when(users.findById(7L)).thenReturn(Optional.of(banned));

        assertThatThrownBy(() -> interceptor.preSend(connect(), null))
            .isInstanceOf(IllegalArgumentException.class);
        verify(sessions, never()).bind(anyString(), anyLong(), any());
    }

    @Test
    void staleTokenVersionCannotConnect() {
        User user = new User();
        user.setEnabled(true);
        user.setTokenVersion(3L);
        when(users.findById(7L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> interceptor.preSend(connect(), null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void connectedSocketIsBoundWithTheTokenExpiry() {
        User user = new User();
        user.setEnabled(true);
        user.setTokenVersion(0L);
        when(users.findById(7L)).thenReturn(Optional.of(user));
        when(userDetails.loadUserByUsername(user.getUsername())).thenReturn(mock(UserDetails.class));
        Instant expiry = Instant.parse("2026-01-01T00:15:00Z");
        when(jwtUtil.getExpiration("t")).thenReturn(expiry);

        interceptor.preSend(connect(), null);

        verify(sessions).bind("s1", 7L, expiry);
    }
}
