package com.example.phantom.presence;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class PresenceRepresentation {
    private final Long id;
    private final boolean online;
    private final Long lastSeen;
}
