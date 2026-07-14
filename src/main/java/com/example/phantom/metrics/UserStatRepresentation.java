package com.example.phantom.metrics;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class UserStatRepresentation {
    private final Long userId;
    private final long count;
    private final long durationSum;
    private final long avgDuration;
}
