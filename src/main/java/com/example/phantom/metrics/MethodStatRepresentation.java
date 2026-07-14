package com.example.phantom.metrics;

import lombok.Getter;

@Getter
public class MethodStatRepresentation {
    private final String method;
    private final long count;
    private final long durationSum;
    private final long avgDuration;

    public MethodStatRepresentation(Object[] row) {
        this.method = (String) row[0];
        this.count = ((Number) row[1]).longValue();
        this.durationSum = ((Number) row[2]).longValue();
        this.avgDuration = count > 0 ? durationSum / count : 0;
    }
}
