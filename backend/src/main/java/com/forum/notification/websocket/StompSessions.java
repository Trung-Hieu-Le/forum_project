package com.forum.notification.websocket;

import com.forum.shared.event.UserSessionsEnded;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Knows which open WebSocket belongs to which user, so a revoked login (logout, password change, ban) also
 * closes its sockets instead of leaving them subscribed until the connection drops. The client reconnects
 * with a fresh access token if it is still allowed to.
 */
@Component
class StompSessions {

    private static final Logger log = LoggerFactory.getLogger(StompSessions.class);

    private final Map<String, WebSocketSession> transports = new ConcurrentHashMap<>();
    private final Map<String, Long> userBySession = new ConcurrentHashMap<>();
    private final Map<String, Instant> expiryBySession = new ConcurrentHashMap<>();

    void opened(WebSocketSession session) {
        transports.put(session.getId(), session);
    }

    void closed(String sessionId) {
        transports.remove(sessionId);
        userBySession.remove(sessionId);
        expiryBySession.remove(sessionId);
    }

    /**
     * Called once STOMP CONNECT proved who the socket belongs to. {@code tokenExpiry} is when the access token
     * used to connect expires: the JWT is checked only at CONNECT, so without this a socket would stay
     * authorised for as long as the connection lives.
     */
    void bind(String sessionId, Long userId, Instant tokenExpiry) {
        userBySession.put(sessionId, userId);
        expiryBySession.put(sessionId, tokenExpiry);
    }

    @Scheduled(fixedDelayString = "${app.websocket.expiry-check-ms:15000}")
    void closeExpired() {
        closeExpired(Instant.now());
    }

    /** Closes every socket whose access token has expired; the client reconnects with a fresh token. */
    void closeExpired(Instant now) {
        expiryBySession.forEach((sessionId, expiry) -> {
            if (!expiry.isAfter(now)) {
                close(sessionId, "token expired");
            }
        });
    }

    @TransactionalEventListener(fallbackExecution = true)
    void onSessionsEnded(UserSessionsEnded event) {
        userBySession.forEach((sessionId, userId) -> {
            if (userId.equals(event.userId())) {
                close(sessionId, "session ended");
            }
        });
    }

    private void close(String sessionId, String reason) {
        WebSocketSession session = transports.get(sessionId);
        if (session == null) {
            return;
        }
        try {
            session.close(CloseStatus.POLICY_VIOLATION.withReason(reason));
        } catch (IOException e) {
            log.debug("Closing WebSocket session {} failed: {}", sessionId, e.toString());
        }
    }
}
