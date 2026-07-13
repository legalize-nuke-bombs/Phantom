package com.example.phantom.notification;

import com.example.phantom.topic.Topic;
import com.example.phantom.user.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

@Service
@Slf4j
public class NotificationPublishService {

    private final NotificationRepository notificationRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;

    private final AtomicLong publishedTotal;

    public NotificationPublishService(NotificationRepository notificationRepository, SimpMessagingTemplate messagingTemplate, ObjectMapper objectMapper) {
        this.notificationRepository = notificationRepository;
        this.messagingTemplate = messagingTemplate;
        this.objectMapper = objectMapper;
        this.publishedTotal = new AtomicLong(0);
    }

    @Transactional
    public void createTopicNotification(Topic topic, NotificationType type, Object payload) {
        Notification notification = new Notification();
        notification.setPublished(false);
        notification.setDestinationType(NotificationDestinationType.TOPIC);
        notification.setDestinationTopic(topic);
        notification.setTimestamp(Instant.now().getEpochSecond());
        notification.setType(type);
        notification.setPayload(objectMapper.valueToTree(payload));
        notificationRepository.save(notification);
    }

    @Transactional
    public void createUserNotification(User user, NotificationType type, Object payload) {
        Notification notification = new Notification();
        notification.setPublished(false);
        notification.setDestinationType(NotificationDestinationType.USER);
        notification.setDestinationUser(user);
        notification.setTimestamp(Instant.now().getEpochSecond());
        notification.setType(type);
        notification.setPayload(objectMapper.valueToTree(payload));
        notificationRepository.save(notification);
    }

    @Scheduled(fixedDelay = 100)
    @Transactional
    public void publishNotifications() {
        List<Notification> notifications = notificationRepository.findByPublishedForPessimisticWrite(false);
        for (Notification notification : notifications) {
            try {
                convertAndSend(notification);
                notification.setPublished(true);
            }
            catch (Exception e) {
                log.warn("failed to publish notification", e);
            }
        }
        notificationRepository.saveAll(notifications);
        publishedTotal.addAndGet(notifications.size());
    }

    private void convertAndSend(Notification notification) {
        String destination = switch (notification.getDestinationType()) {
            case USER -> WsDestinations.user(notification.getDestinationUser().getId());
            case TOPIC -> WsDestinations.topic(notification.getDestinationTopic().getId());
        };
        messagingTemplate.convertAndSend(destination, new NotificationRepresentation(notification));
    }

    @Scheduled(fixedDelay = 60 * 1000)
    public void printStats() {
        log.info("published total {}", publishedTotal);
    }

    @Scheduled(cron = "0 0 0 * * *")
    public void cleanStats() {
        log.info("cleaning stats");
        publishedTotal.set(0);
    }
}
