package com.example.phantom.notification;

import com.example.phantom.jwt.JwtTokenProvider;
import com.example.phantom.topic.TopicAccessService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.List;

@Component
@Slf4j
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private final JwtTokenProvider jwtTokenProvider;
    private final TopicAccessService topicAccessService;

    public StompAuthChannelInterceptor(JwtTokenProvider jwtTokenProvider, TopicAccessService topicAccessService) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.topicAccessService = topicAccessService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        if (command == null) {
            return message;
        }

        switch (command) {
            case CONNECT -> {
                Long userId = resolveUserId(accessor.getFirstNativeHeader("Authorization"));
                if (userId == null) {
                    log.info("rejected unauthorized connect attempt: userId is null");
                    throw new MessagingException("unauthorized");
                }
                accessor.setUser(new UsernamePasswordAuthenticationToken(userId, null, List.of()));
                log.info("user {} connected successful", userId);
            }
            case SUBSCRIBE -> {
                Long userId = currentUserId(accessor);
                if (userId == null) {
                    log.info("rejected unauthorized subscribe attempt: userId is null");
                    throw new MessagingException("unauthorized");
                }
                String destination = accessor.getDestination();
                if (destination == null || !topicAccessService.canReadWs(userId, destination)) {
                    log.info("rejected unauthorized subscribe attempt: user {} does not have permission to read destination {}", userId, destination);
                    return null;
                }
                log.info("subscribe successful: user {} destination {}", userId, destination);
            }
            case SEND -> {
                log.info("rejected client SEND: user {} -> {}", currentUserId(accessor), accessor.getDestination());
                return null;
            }
            case MESSAGE -> {
                String destination = accessor.getDestination();
                Long userId = currentUserId(accessor);
                if (userId != null && destination != null) {
                    if (!topicAccessService.canReadWs(userId, destination)) {
                        log.warn("rejected outbound message: user {} no longer has permission for {}", userId, destination);
                        return null;
                    }
                }
            }
        }

        return message;
    }

    private Long resolveUserId(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            return null;
        }
        return jwtTokenProvider.getUserIdFromToken(authorizationHeader.substring(7)).orElse(null);
    }

    private Long currentUserId(StompHeaderAccessor accessor) {
        Principal user = accessor.getUser();
        if (user == null) {
            return null;
        }
        try {
            return Long.valueOf(user.getName());
        }
        catch (NumberFormatException e) {
            return null;
        }
    }
}
