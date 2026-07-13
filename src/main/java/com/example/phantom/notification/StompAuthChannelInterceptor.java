package com.example.phantom.notification;

import com.example.phantom.jwt.JwtTokenProvider;
import com.example.phantom.topic.TopicAccessService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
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
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Slf4j
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private final JwtTokenProvider jwtTokenProvider;
    private final TopicAccessService topicAccessService;
    private final Map<String, Long> sessionUsers = new ConcurrentHashMap<>();

    public StompAuthChannelInterceptor(JwtTokenProvider jwtTokenProvider, TopicAccessService topicAccessService) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.topicAccessService = topicAccessService;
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
                    sessionUsers.put(accessor.getSessionId(), userId);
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
            Long userId = sessionUsers.get(outbound.getSessionId());
            if (userId != null && destination != null && !topicAccessService.canReadWs(userId, destination)) {
                log.warn("rejected outbound message: user {} no longer has permission for {}", userId, destination);
                return null;
            }
        }

        return message;
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        sessionUsers.remove(event.getSessionId());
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
