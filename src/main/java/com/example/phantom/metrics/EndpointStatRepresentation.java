package com.example.phantom.metrics;

import lombok.Getter;

@Getter
public class EndpointStatRepresentation {
    private final String method;
    private final String endpoint;
    private final long count;
    private final long durationSum;
    private final long avgDuration;

    public EndpointStatRepresentation(Object[] row) {
        this.method = (String) row[0];
        this.endpoint = (String) row[1];
        this.count = ((Number) row[2]).longValue();
        this.durationSum = ((Number) row[3]).longValue();
        this.avgDuration = count > 0 ? durationSum / count : 0;
    }
}
