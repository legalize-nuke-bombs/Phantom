package com.example.phantom.chat.message;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class ReactionCount {
    private final String reaction;
    private final long count;
}
