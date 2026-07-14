package com.example.phantom.chat.viewing;

import com.example.phantom.chat.message.MessageRepository;
import com.example.phantom.user.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Component
public class ViewingWriter {

    private final ViewingRepository viewingRepository;
    private final UserRepository userRepository;
    private final MessageRepository messageRepository;

    public ViewingWriter(ViewingRepository viewingRepository, UserRepository userRepository, MessageRepository messageRepository) {
        this.viewingRepository = viewingRepository;
        this.userRepository = userRepository;
        this.messageRepository = messageRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<ViewingRepresentation> insertIfAbsent(Long userId, Long messageId, long timestamp) {
        try {
            Viewing viewing = new Viewing();
            viewing.setUser(userRepository.getReferenceById(userId));
            viewing.setMessage(messageRepository.getReferenceById(messageId));
            viewing.setTimestamp(timestamp);
            viewing = viewingRepository.saveAndFlush(viewing);
            return Optional.of(new ViewingRepresentation(viewing, null, true));
        }
        catch (DataIntegrityViolationException alreadyViewed) {
            return Optional.empty();
        }
    }
}
