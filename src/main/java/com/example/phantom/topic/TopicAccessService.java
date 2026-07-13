package com.example.phantom.topic;

import com.example.phantom.notification.WsDestinations;
import com.example.phantom.user.User;
import com.example.phantom.user.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
public class TopicAccessService {

    private final UserRepository userRepository;
    private final TopicRepository topicRepository;

    private final long maxCache;
    private final long maxCacheDurationS;
    private volatile Instant cacheTimestamp;
    private final Map<Long, Map<String, Boolean>> cache;

    private long dbCallsGranted;
    private long dbCallsRejected;
    private long cacheUsesGranted;
    private long cacheUsesRejected;

    public TopicAccessService(UserRepository userRepository, TopicRepository topicRepository, @Value("${topic.access.max-cache}") Long topicAccessMaxCache, @Value("${topic.access.max-cache-duration-s}") Long topicAccessMaxCacheDurationS) {
        this.userRepository = userRepository;
        this.topicRepository = topicRepository;

        this.maxCache = topicAccessMaxCache;
        this.maxCacheDurationS = topicAccessMaxCacheDurationS;
        this.cacheTimestamp = Instant.now();
        this.cache = new ConcurrentHashMap<>();

        this.dbCallsGranted = 0;
        this.dbCallsRejected = 0;
        this.cacheUsesGranted = 0;
        this.cacheUsesRejected = 0;
    }

    public boolean canReadWs(Long userId, String destination) {
        if (destination.startsWith(WsDestinations.USERS_PREFIX)) {
            return canReadUser(userId, destination.substring(WsDestinations.USERS_PREFIX.length()));
        }
        if (destination.startsWith(WsDestinations.TOPIC_PREFIX)) {
            return canReadTopic(userId, destination.substring(WsDestinations.TOPIC_PREFIX.length()));
        }
        return false;
    }

    public boolean canReadUser(Long userId, String destinationUserId) {
        return String.valueOf(userId).equals(destinationUserId);
    }

    public boolean canReadTopic(Long userId, String destinationTopicId) {
        Map<String, Boolean> topicCache = cache.get(userId);
        if (topicCache != null) {
            Boolean cached = topicCache.get(destinationTopicId);
            if (cached != null) {
                if (cached) {
                    cacheUsesGranted++;
                    return true;
                }
                else {
                    cacheUsesRejected++;
                    return false;
                }
            }
        }

        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            dbCallsRejected++;
            return false;
        }

        boolean result = !topicRepository.findAccessibleTopicIds(
                user.getRole().getChatModeratorAccess(),
                user.getRole().getOwnerAccess(),
                userId,
                destinationTopicId,
                null, null
        ).isEmpty();

        try {
            cache.putIfAbsent(userId, new ConcurrentHashMap<>());
            cache.get(userId).put(destinationTopicId, result);
        }
        catch (Exception e) {
            log.warn("exception happened during cache upgrade user {} topic {}", userId, destinationTopicId, e);
        }

        if (result) {
            dbCallsGranted++;
            return true;
        }

        dbCallsRejected++;
        return false;
    }

    @EventListener
    public void revalidation(TopicAccessRevalidationRequiredEvent event) {
        String topicId = event.topicId();
        Long userId = event.userId();

        Map<String, Boolean> topicCache = cache.get(userId);
        if (topicCache != null) {
            if (topicId == null) {
                if (cache.remove(userId) == null) {
                    log.info("revalidation user {}: no cached value to delete", userId);
                }
                else {
                    log.info("revalidation user {}: cached value deleted", userId);
                }
            }
            else {
                if (topicCache.remove(topicId) == null) {
                    log.info("revalidation user {} topic {}: no cached value to delete", userId, topicId);
                }
                else {
                    log.info("revalidation user {} topic {}: cached value deleted", userId, topicId);
                }
            }
        }
    }

    @Scheduled(fixedDelay = 60 * 1000)
    public void cleanCache() {
        long users = cache.size(), topics = 0;
        for (var topicCache : cache.values()) {
            topics += topicCache.size();
        }

        Instant now = Instant.now();

        long total = users + topics;
        if (total >= maxCache || now.getEpochSecond() - cacheTimestamp.getEpochSecond() >= maxCacheDurationS) {
            log.info("users {} topics {} total {}. last cleaning {} now {} topicAccessMaxCacheDuration set as {}. topicAccessMaxCache set as {}. cache cleaned", users, topics, total, cacheTimestamp, now, maxCacheDurationS, maxCache);
            cacheTimestamp = now;
            cache.clear();
        }
        else {
            log.info("users {} topics {} total {}. last cleaning {} now {} topicAccessMaxCacheDuration set as {}. topicAccessMaxCache set as {}. no action required", users, topics, total, cacheTimestamp, now, maxCacheDurationS, maxCache);
        }
    }

    @Scheduled(fixedDelay = 60 * 1000)
    public void printStats() {
        log.info("db total {} (granted {}, rejected {}). cache total {} (granted {}, rejected {})", dbCallsGranted + dbCallsRejected, dbCallsGranted, dbCallsRejected, cacheUsesGranted + cacheUsesRejected, cacheUsesGranted, cacheUsesRejected);
    }

    @Scheduled(cron = "0 0 0 * * *")
    public void cleanStats() {
        log.info("cleaning stats");
        dbCallsGranted = 0;
        dbCallsRejected = 0;
        cacheUsesGranted = 0;
        cacheUsesRejected = 0;
    }
}
