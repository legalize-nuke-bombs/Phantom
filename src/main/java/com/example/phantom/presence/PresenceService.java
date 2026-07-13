package com.example.phantom.presence;

import com.example.phantom.ratelimit.RateLimitAction;
import com.example.phantom.ratelimit.RateLimitService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.security.Principal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
public class PresenceService {

    private final PresenceRepository presenceRepository;
    private final RateLimitService rateLimitService;
    private final Map<Long, Set<String>> userSessions = new ConcurrentHashMap<>();

    public PresenceService(PresenceRepository presenceRepository, RateLimitService rateLimitService) {
        this.presenceRepository = presenceRepository;
        this.rateLimitService = rateLimitService;
    }

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        Long userId = principalToUserId(event.getUser());
        String sessionId = StompHeaderAccessor.wrap(event.getMessage()).getSessionId();
        if (userId == null || sessionId == null) {
            return;
        }
        userSessions.compute(userId, (k, sessions) -> {
            Set<String> current = (sessions == null) ? ConcurrentHashMap.newKeySet() : sessions;
            current.add(sessionId);
            return current;
        });
    }

    @EventListener
    @Transactional
    public void onDisconnect(SessionDisconnectEvent event) {
        Long userId = principalToUserId(event.getUser());
        if (userId == null) {
            return;
        }
        String sessionId = event.getSessionId();
        Set<String> remaining = userSessions.computeIfPresent(userId, (k, sessions) -> {
            sessions.remove(sessionId);
            return sessions.isEmpty() ? null : sessions;
        });
        if (remaining == null) {
            presenceRepository.updateLastSeen(userId, Instant.now().getEpochSecond());
        }
    }

    public boolean isOnline(Long userId) {
        Set<String> sessions = userSessions.get(userId);
        return sessions != null && !sessions.isEmpty();
    }

    public List<PresenceRepresentation> get(Long userId, List<Long> ids) {
        rateLimitService.startAction(userId, RateLimitAction.PAGINATION, ids.size());

        Map<Long, Long> lastSeenById = new HashMap<>();
        for (Presence presence : presenceRepository.findByIds(ids)) {
            lastSeenById.put(presence.getId(), presence.getLastSeen());
        }

        return ids.stream()
                .map(id -> new PresenceRepresentation(id, isOnline(id), lastSeenById.get(id)))
                .toList();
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
