package com.example.phantom.chat.viewing;

import com.example.phantom.user.UserShortRepresentation;
import lombok.Getter;

import java.util.UUID;

@Getter
public class ViewingRepresentation {
    private final Long id;
    private final Long messageId;
    private final UUID chatId;
    private final UserShortRepresentation user;
    private final Long timestamp;
    private final String reaction;
    private final String previousReaction;
    private final boolean created;

    public ViewingRepresentation(Viewing viewing, String previousReaction, boolean created) {
        this.id = viewing.getId();
        this.messageId = viewing.getMessage().getId();
        this.chatId = viewing.getMessage().getChat().getId();
        this.user = new UserShortRepresentation(viewing.getUser());
        this.timestamp = viewing.getTimestamp();
        this.reaction = viewing.getReaction();
        this.previousReaction = previousReaction;
        this.created = created;
    }
}
