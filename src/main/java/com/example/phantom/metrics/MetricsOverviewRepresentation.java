package com.example.phantom.metrics;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

@Getter
@AllArgsConstructor
public class MetricsOverviewRepresentation {
    private final long totalCount;
    private final long totalDuration;
    private final long avgDuration;
    private final List<EndpointStatRepresentation> endpoints;
}
