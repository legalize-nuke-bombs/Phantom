package com.example.phantom.notification;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class WebSocketSessionRegistry {

    private final Map<String, Long> sessionUsers = new ConcurrentHashMap<>();

    public void register(String sessionId, Long userId) {
        sessionUsers.put(sessionId, userId);
    }

    public Long userId(String sessionId) {
        return sessionUsers.get(sessionId);
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        sessionUsers.remove(event.getSessionId());
    }
}
