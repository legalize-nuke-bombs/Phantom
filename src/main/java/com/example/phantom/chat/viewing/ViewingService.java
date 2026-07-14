package com.example.phantom.chat.viewing;

import com.example.phantom.chat.banlist.BanlistService;
import com.example.phantom.chat.chat.Chat;
import com.example.phantom.chat.chat.ChatRepository;
import com.example.phantom.chat.message.Message;
import com.example.phantom.chat.message.MessageRepository;
import com.example.phantom.exception.ApiException;
import com.example.phantom.exception.ErrorCode;
import com.example.phantom.notification.MessageReceivedReadEvent;
import com.example.phantom.notification.NotificationPublishService;
import com.example.phantom.notification.NotificationType;
import com.example.phantom.ratelimit.RateLimitAction;
import com.example.phantom.ratelimit.RateLimitService;
import com.example.phantom.topic.Topic;
import com.example.phantom.topic.TopicAccessService;
import com.example.phantom.user.User;
import com.example.phantom.user.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
public class ViewingService {

    private final UserRepository userRepository;
    private final ChatRepository chatRepository;
    private final MessageRepository messageRepository;
    private final ViewingRepository viewingRepository;
    private final RateLimitService rateLimitService;
    private final BanlistService banlistService;
    private final NotificationPublishService notificationPublishService;
    private final TopicAccessService topicAccessService;
    private final ViewingWriter viewingWriter;

    public ViewingService(UserRepository userRepository, ChatRepository chatRepository, MessageRepository messageRepository, ViewingRepository viewingRepository, RateLimitService rateLimitService, BanlistService banlistService, NotificationPublishService notificationPublishService, TopicAccessService topicAccessService, ViewingWriter viewingWriter) {
        this.userRepository = userRepository;
        this.chatRepository = chatRepository;
        this.messageRepository = messageRepository;
        this.viewingRepository = viewingRepository;
        this.rateLimitService = rateLimitService;
        this.banlistService = banlistService;
        this.notificationPublishService = notificationPublishService;
        this.topicAccessService = topicAccessService;
        this.viewingWriter = viewingWriter;
    }

    @Transactional
    public void readChat(Long userId, ReadChatRequest request) {
        UUID chatId = request.getChatId();

        Chat chat = chatRepository.findById(chatId).orElseThrow(() -> new ApiException(ErrorCode.CHAT_NOT_FOUND));
        if (!topicAccessService.canReadTopic(userId, chat.getTopic().getId())) {
            throw new ApiException(ErrorCode.CHAT_NOT_FOUND);
        }

        if (chat.getTopic().getAllowAuthorized()) {
            return;
        }

        List<Long> unviewed = viewingRepository.findUnviewedMessageIds(chatId, userId);
        long timestamp = Instant.now().getEpochSecond();
        int inserted = 0;
        for (Long messageId : unviewed) {
            Optional<ViewingRepresentation> created = viewingWriter.insertIfAbsent(userId, messageId, timestamp);
            if (created.isPresent()) {
                notificationPublishService.createTopicNotification(chat.getTopic(), NotificationType.VIEWING, created.get());
                inserted++;
            }
        }
        log.info("user {} read chat {}: {} new views", userId, chatId, inserted);
    }

    @Transactional
    public void postReaction(Long userId, PostReactionRequest request) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));
        Message message = messageRepository.findById(request.getMessageId()).orElseThrow(() -> new ApiException(ErrorCode.MESSAGE_NOT_FOUND));
        Topic topic = message.getChat().getTopic();

        if (!topicAccessService.canReadTopic(userId, topic.getId())) {
            throw new ApiException(ErrorCode.NO_PERMISSION);
        }
        banlistService.validateChatPermission(userId);
        rateLimitService.startAction(userId, RateLimitAction.SEND_MESSAGE, 1);

        Optional<Viewing> existing = viewingRepository.findByMessageIdAndUserId(request.getMessageId(), userId);
        boolean created = existing.isEmpty();
        String previousReaction = existing.map(Viewing::getReaction).orElse(null);
        Viewing viewing = existing.orElseGet(() -> {
            Viewing fresh = new Viewing();
            fresh.setUser(user);
            fresh.setMessage(message);
            fresh.setTimestamp(Instant.now().getEpochSecond());
            return fresh;
        });
        viewing.setReaction(request.getReaction());
        viewing = viewingRepository.save(viewing);

        notificationPublishService.createTopicNotification(topic, NotificationType.VIEWING, new ViewingRepresentation(viewing, previousReaction, created));
        log.info("user {} reacted to message {}", userId, request.getMessageId());
    }

    @Transactional
    public void deleteReaction(Long userId, DeleteReactionRequest request) {
        Viewing viewing = viewingRepository.findByMessageIdAndUserId(request.getMessageId(), userId).orElseThrow(() -> new ApiException(ErrorCode.VIEWING_NOT_FOUND));
        Topic topic = viewing.getMessage().getChat().getTopic();

        if (!topicAccessService.canReadTopic(userId, topic.getId())) {
            throw new ApiException(ErrorCode.NO_PERMISSION);
        }
        rateLimitService.startAction(userId, RateLimitAction.SEND_MESSAGE, 1);

        String previousReaction = viewing.getReaction();
        viewing.setReaction(null);
        viewing = viewingRepository.save(viewing);

        notificationPublishService.createTopicNotification(topic, NotificationType.VIEWING, new ViewingRepresentation(viewing, previousReaction, false));
        log.info("user {} removed reaction from message {}", userId, request.getMessageId());
    }

    @EventListener
    public void onMessageReceivedReadEvent(MessageReceivedReadEvent event) {
        Message message = messageRepository.findById(event.messageId()).orElse(null);
        if (message == null) {
            return;
        }
        if (message.getChat().getTopic().getAllowAuthorized()) {
            return;
        }
        User user = userRepository.findById(event.userId()).orElse(null);
        if (user == null) {
            return;
        }
        try {
            Viewing viewing = new Viewing();
            viewing.setUser(user);
            viewing.setMessage(message);
            viewing.setTimestamp(Instant.now().getEpochSecond());
            viewing = viewingRepository.save(viewing);
            notificationPublishService.createTopicNotification(message.getChat().getTopic(), NotificationType.VIEWING, new ViewingRepresentation(viewing, null, true));
        }
        catch (DataIntegrityViolationException ignored) {

        }
    }
}
