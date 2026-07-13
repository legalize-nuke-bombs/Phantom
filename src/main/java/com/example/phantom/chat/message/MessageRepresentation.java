package com.example.phantom.chat.message;

import com.example.phantom.disk.FileRepresentation;
import com.example.phantom.user.UserShortRepresentation;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Getter
public class MessageRepresentation {
    private final Long id;
    private final UUID chatId;
    private final UserShortRepresentation user;
    private final Long timestamp;
    private final String content;
    private final FileRepresentation attachment;
    private final long views;
    private final List<ReactionCount> reactions;
    private final String myReaction;

    public MessageRepresentation(Message message) {
        this(message, 0, List.of(), null);
    }

    public MessageRepresentation(Message message, long views, List<ReactionCount> reactions, String myReaction) {
        this.id = message.getId();
        this.chatId = message.getChat().getId();
        this.user = new UserShortRepresentation(message.getUser());
        this.timestamp = message.getTimestamp();
        this.content = message.getContent();
        this.attachment = message.getAttachment() != null ? new FileRepresentation(message.getAttachment()) : null;
        this.views = views;
        this.reactions = reactions;
        this.myReaction = myReaction;
    }
}
