package com.example.phantom.notification;

import com.example.phantom.jwt.JwtTokenProvider;
import com.example.phantom.topic.TopicAccessService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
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
    private final WebSocketSessionRegistry sessionRegistry;

    public StompAuthChannelInterceptor(JwtTokenProvider jwtTokenProvider, TopicAccessService topicAccessService, WebSocketSessionRegistry sessionRegistry) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.topicAccessService = topicAccessService;
        this.sessionRegistry = sessionRegistry;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);

        if (accessor != null && accessor.getCommand() != null) {
            switch (accessor.getCommand()) {
                case CONNECT -> {
                    Long userId = resolveUserId(accessor.getFirstNativeHeader("Authorization"));
                    if (userId == null) {
                        log.info("rejected unauthorized connect attempt: userId is null");
                        throw new MessagingException("unauthorized");
                    }
                    accessor.setUser(new UsernamePasswordAuthenticationToken(userId, null, List.of()));
                    sessionRegistry.register(accessor.getSessionId(), userId);
                    log.info("user {} connected successful", userId);
                }
                case SUBSCRIBE -> {
                    Long userId = principalToUserId(accessor.getUser());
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
                    log.info("rejected client SEND: user {} -> {}", principalToUserId(accessor.getUser()), accessor.getDestination());
                    return null;
                }
            }
            return message;
        }

        SimpMessageHeaderAccessor outbound = MessageHeaderAccessor.getAccessor(message, SimpMessageHeaderAccessor.class);
        if (outbound != null && outbound.getMessageType() == SimpMessageType.MESSAGE) {
            String destination = outbound.getDestination();
            Long userId = sessionRegistry.userId(outbound.getSessionId());
            if (userId != null && destination != null && !topicAccessService.canReadWs(userId, destination)) {
                log.warn("rejected outbound message: user {} no longer has permission for {}", userId, destination);
                return null;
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

    private Long principalToUserId(Principal user) {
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
