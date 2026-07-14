package com.example.phantom.metrics;

import lombok.Getter;

@Getter
public class UserStatRepresentation {
    private final Long userId;
    private final long count;
    private final long durationSum;
    private final long avgDuration;

    public UserStatRepresentation(Object[] row) {
        this.userId = (Long) row[0];
        this.count = ((Number) row[1]).longValue();
        this.durationSum = ((Number) row[2]).longValue();
        this.avgDuration = count > 0 ? durationSum / count : 0;
    }
}
