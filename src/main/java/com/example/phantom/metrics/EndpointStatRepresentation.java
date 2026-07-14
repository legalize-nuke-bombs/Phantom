package com.example.phantom.metrics;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class EndpointStatRepresentation {
    private final String method;
    private final String endpoint;
    private final long count;
    private final long durationSum;
    private final long avgDuration;
}
