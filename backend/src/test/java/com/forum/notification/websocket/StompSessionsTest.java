package com.forum.notification.websocket;

import com.forum.shared.event.UserSessionsEnded;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StompSessionsTest {

    private final StompSessions sessions = new StompSessions();

    private WebSocketSession open(String id, Long userId) {
        WebSocketSession socket = mock(WebSocketSession.class);
        when(socket.getId()).thenReturn(id);
        sessions.opened(socket);
        sessions.bind(id, userId, Instant.now().plusSeconds(600));
        return socket;
    }

    @Test
    void endedSessionsCloseOnlyThatUsersSockets() throws Exception {
        WebSocketSession first = open("a", 1L);
        WebSocketSession second = open("b", 1L);
        WebSocketSession other = open("c", 2L);

        sessions.onSessionsEnded(new UserSessionsEnded(1L));

        verify(first).close(any(CloseStatus.class));
        verify(second).close(any(CloseStatus.class));
        verify(other, never()).close(any(CloseStatus.class));
    }

    @Test
    void closedSocketIsForgotten() throws Exception {
        WebSocketSession socket = open("a", 1L);
        sessions.closed("a");

        sessions.onSessionsEnded(new UserSessionsEnded(1L));

        verify(socket, never()).close(any(CloseStatus.class));
    }

    @Test
    void socketNotYetAuthenticatedIsLeftAlone() throws Exception {
        WebSocketSession socket = mock(WebSocketSession.class);
        when(socket.getId()).thenReturn("x");
        sessions.opened(socket);

        sessions.onSessionsEnded(new UserSessionsEnded(1L));

        verify(socket, never()).close(any(CloseStatus.class));
    }

    @Test
    void socketIsClosedOnceItsAccessTokenHasExpired() throws Exception {
        WebSocketSession expired = mock(WebSocketSession.class);
        when(expired.getId()).thenReturn("old");
        sessions.opened(expired);
        sessions.bind("old", 1L, Instant.parse("2026-01-01T00:00:00Z"));
        WebSocketSession valid = open("new", 2L);

        sessions.closeExpired(Instant.parse("2026-01-01T00:00:01Z"));

        verify(expired).close(any(CloseStatus.class));
        verify(valid, never()).close(any(CloseStatus.class));
    }

    @Test
    void socketWithTokenStillValidIsKept() throws Exception {
        WebSocketSession socket = open("a", 1L);

        sessions.closeExpired(Instant.now());

        verify(socket, never()).close(any(CloseStatus.class));
    }
}
