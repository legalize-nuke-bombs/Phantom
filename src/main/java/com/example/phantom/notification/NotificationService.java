package com.example.phantom.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.example.phantom.exception.ApiException;
import com.example.phantom.exception.ErrorCode;
import com.example.phantom.topic.TopicAccessService;
import com.example.phantom.topic.TopicService;
import com.example.phantom.ratelimit.RateLimitAction;
import com.example.phantom.ratelimit.RateLimitService;
import com.example.phantom.user.User;
import com.example.phantom.user.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

@Service
@Slf4j
public class NotificationService {

    private final UserRepository userRepository;
    private final TopicService topicService;
    private final TopicAccessService topicAccessService;
    private final NotificationRepository notificationRepository;
    private final ReadNotificationRepository readNotificationRepository;
    private final RateLimitService rateLimitService;
    private final ApplicationEventPublisher eventPublisher;

    public NotificationService(UserRepository userRepository, TopicService topicService, TopicAccessService topicAccessService, NotificationRepository notificationRepository, ReadNotificationRepository readNotificationRepository, RateLimitService rateLimitService, ApplicationEventPublisher eventPublisher) {
        this.userRepository = userRepository;
        this.topicService = topicService;
        this.topicAccessService = topicAccessService;
        this.notificationRepository = notificationRepository;
        this.readNotificationRepository = readNotificationRepository;
        this.rateLimitService = rateLimitService;
        this.eventPublisher = eventPublisher;
    }

    public List<NotificationRepresentation> get(Long userId, Boolean notReadOnly, Long before, Integer limit) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.NOT_AUTHENTICATED));

        rateLimitService.startAction(userId, RateLimitAction.PAGINATION, limit);

        Pageable pageable = PageRequest.of(0, limit);
        List<Notification> notifications = notificationRepository.findRelevant(
                NotificationDestinationType.USER,
                NotificationDestinationType.TOPIC,
                notReadOnly,
                userId,
                user.getRegisteredAt(),
                topicService.get(userId),
                before,
                pageable
        );
        return notifications.stream().map(NotificationRepresentation::new).toList();
    }

    public Void read(Long userId, ReadNotificationsRequest request) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));

        List<Long> ids = request.getIds();
        rateLimitService.startAction(userId, RateLimitAction.PAGINATION, ids.size());

        List<Notification> notifications = notificationRepository.findAllById(ids);

        long forbidden = 0, alreadyMarked = 0, marked = 0;
        for (Notification notification : notifications) {
            boolean ok = true;
            switch (notification.getDestinationType()) {
                case USER -> {
                    if (!Objects.equals(notification.getDestinationUser().getId(), user.getId())) {
                        ok = false;
                    }
                }
                case TOPIC -> {
                    if (!topicAccessService.canReadTopic(user.getId(), notification.getDestinationTopic().getId())) {
                        ok = false;
                    }
                }
                default -> {
                    log.warn("unexpected notification type {}", notification.getDestinationType());
                    ok = false;
                }
            }

            if (!ok) {
                forbidden++;
                continue;
            }

            try {
                ReadNotification readNotification = new ReadNotification();
                readNotification.setNotification(notification);
                readNotification.setUser(user);
                readNotificationRepository.save(readNotification);
                marked++;
                publishMessageReceivedRead(user, notification);
            }
            catch (DataIntegrityViolationException e) {
                alreadyMarked++;
            }
        }

        log.info("user {} requested to mark {} notifications as read, marked {} alreadyMarked {} forbidden {}", userId, notifications.size(), marked, alreadyMarked, forbidden);
        return null;
    }

    private void publishMessageReceivedRead(User user, Notification notification) {
        if (notification.getType() != NotificationType.MESSAGE_RECEIVED) {
            return;
        }
        JsonNode payload = notification.getPayload();
        if (payload == null || !payload.hasNonNull("id")) {
            return;
        }
        try {
            eventPublisher.publishEvent(new MessageReceivedReadEvent(user.getId(), payload.get("id").asLong()));
        }
        catch (Exception e) {
            log.warn("failed to publish MessageReceivedReadEvent for notification {}", notification.getId(), e);
        }
    }
}
