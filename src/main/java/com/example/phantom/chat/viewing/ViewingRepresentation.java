package com.example.phantom.chat.viewing;

import com.example.phantom.user.UserShortRepresentation;
import lombok.Getter;

@Getter
public class ViewingRepresentation {
    private final Long id;
    private final Long messageId;
    private final UserShortRepresentation user;
    private final Long timestamp;
    private final String reaction;

    public ViewingRepresentation(Viewing viewing) {
        this.id = viewing.getId();
        this.messageId = viewing.getMessage().getId();
        this.user = new UserShortRepresentation(viewing.getUser());
        this.timestamp = viewing.getTimestamp();
        this.reaction = viewing.getReaction();
    }
}
