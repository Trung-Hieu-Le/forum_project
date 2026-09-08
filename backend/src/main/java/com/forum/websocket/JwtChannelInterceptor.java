package com.forum.websocket;

import com.forum.entity.User;
import com.forum.repository.UserRepository;
import com.forum.security.CustomUserDetails;
import com.forum.security.JwtUtil;
import com.forum.security.UserDetailsServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
@Slf4j
public class JwtChannelInterceptor implements ChannelInterceptor {
    private static final String INBOX_USER_DESTINATION = "/user/queue/notifications";

    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;
    private final UserDetailsServiceImpl userDetailsService;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        if (command == StompCommand.CONNECT) {
            authenticateConnect(accessor);
            return message;
        }

        if (command == StompCommand.SUBSCRIBE) {
            authorizeSubscribe(accessor);
            return message;
        }

        if (command == StompCommand.SEND) {
            throw new IllegalArgumentException("STOMP SEND is not allowed");
        }

        return message;
    }

    private void authenticateConnect(StompHeaderAccessor accessor) {
        String token = extractToken(accessor);
        if (!StringUtils.hasText(token) || !jwtUtil.validateToken(token)) {
            throw new IllegalArgumentException("Missing or invalid JWT for WebSocket CONNECT");
        }

        Long userId = jwtUtil.getUserIdFromToken(token);
        Long tokenVersion = jwtUtil.extractTokenVersion(token);
        User user = userRepository.findById(userId).orElse(null);
        if (user == null || !user.getTokenVersion().equals(tokenVersion)) {
            throw new IllegalArgumentException("Invalid JWT user for WebSocket CONNECT");
        }

        CustomUserDetails userDetails = userDetailsService.buildUserDetails(user);
        UsernamePasswordAuthenticationToken authentication =
            new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
        accessor.setUser(authentication);
    }

    private void authorizeSubscribe(StompHeaderAccessor accessor) {
        if (accessor.getUser() == null) {
            throw new IllegalArgumentException("Unauthenticated SUBSCRIBE");
        }

        String destination = accessor.getDestination();
        if (!INBOX_USER_DESTINATION.equals(destination)) {
            // Block direct /queue/** and /topic/** (cross-user Simple Broker leak)
            throw new IllegalArgumentException("Subscribing to destination is not allowed");
        }
    }

    private String extractToken(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (StringUtils.hasText(header) && header.startsWith("Bearer ")) {
            return header.substring(7);
        }
        if (StringUtils.hasText(header)) {
            return header;
        }
        return null;
    }
}
