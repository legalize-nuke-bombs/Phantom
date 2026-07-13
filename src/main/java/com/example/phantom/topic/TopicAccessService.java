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
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Service
@Slf4j
public class TopicAccessService {

    private final UserRepository userRepository;
    private final TopicRepository topicRepository;

    private final long maxCache;
    private final long maxCacheDurationS;
    private volatile Instant cacheTimestamp;
    private final Map<Long, Set<String>> cache;
    private final Object cacheLock = new Object();

    private final AtomicLong dbCallsGranted;
    private final AtomicLong dbCallsRejected;
    private final AtomicLong cacheUsesGranted;
    private final AtomicLong cacheUsesRejected;

    public TopicAccessService(UserRepository userRepository, TopicRepository topicRepository, @Value("${topic.access.max-cache}") Long topicAccessMaxCache, @Value("${topic.access.max-cache-duration-s}") Long topicAccessMaxCacheDurationS) {
        this.userRepository = userRepository;
        this.topicRepository = topicRepository;

        this.maxCache = topicAccessMaxCache;
        this.maxCacheDurationS = topicAccessMaxCacheDurationS;
        this.cacheTimestamp = Instant.now();
        this.cache = new ConcurrentHashMap<>();

        this.dbCallsGranted = new AtomicLong(0);
        this.dbCallsRejected = new AtomicLong(0);
        this.cacheUsesGranted = new AtomicLong(0);
        this.cacheUsesRejected = new AtomicLong(0);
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
        Set<String> topicCache = cache.get(userId);
        if (topicCache != null && topicCache.contains(destinationTopicId)) {
            cacheUsesGranted.incrementAndGet();
            return true;
        }

        synchronized (cacheLock) {
            topicCache = cache.get(userId);
            if (topicCache != null && topicCache.contains(destinationTopicId)) {
                cacheUsesGranted.incrementAndGet();
                return true;
            }

            User user = userRepository.findById(userId).orElse(null);
            if (user == null) {
                dbCallsRejected.incrementAndGet();
                return false;
            }

            boolean result = !topicRepository.findAccessibleTopicIds(
                    user.getRole().getChatModeratorAccess(),
                    user.getRole().getOwnerAccess(),
                    userId,
                    destinationTopicId,
                    null, null
            ).isEmpty();

            if (result) {
                cache.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(destinationTopicId);
                dbCallsGranted.incrementAndGet();
                return true;
            }

            dbCallsRejected.incrementAndGet();
            return false;
        }
    }

    @EventListener
    public void revalidation(TopicAccessRevalidationRequiredEvent event) {
        String topicId = event.topicId();
        Long userId = event.userId();

        synchronized (cacheLock) {
            Set<String> topicCache = cache.get(userId);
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
                    if (!topicCache.remove(topicId)) {
                        log.info("revalidation user {} topic {}: no cached value to delete", userId, topicId);
                    }
                    else {
                        log.info("revalidation user {} topic {}: cached value deleted", userId, topicId);
                    }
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
            log.info("users {} topics {}. last cleaning {} now {} topicAccessMaxCacheDuration set as {}. topicAccessMaxCache set as {}. cache cleaned", users, topics, cacheTimestamp, now, maxCacheDurationS, maxCache);
            cacheTimestamp = now;
            cache.clear();
        }
        else {
            log.info("users {} topics {}. last cleaning {} now {} topicAccessMaxCacheDuration set as {}. topicAccessMaxCache set as {}. no action required", users, topics, cacheTimestamp, now, maxCacheDurationS, maxCache);
        }
    }

    @Scheduled(fixedDelay = 60 * 1000)
    public void printStats() {
        log.info("db total {} (granted {}, rejected {}). cache total {} (granted {}, rejected {})", dbCallsGranted.get() + dbCallsRejected.get(), dbCallsGranted, dbCallsRejected, cacheUsesGranted.get() + cacheUsesRejected.get(), cacheUsesGranted, cacheUsesRejected);
    }

    @Scheduled(cron = "0 0 0 * * *")
    public void cleanStats() {
        log.info("cleaning stats");
        dbCallsGranted.set(0);
        dbCallsRejected.set(0);
        cacheUsesGranted.set(0);
        cacheUsesRejected.set(0);
    }
}
