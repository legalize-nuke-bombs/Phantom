package com.example.phantom.metrics;

import lombok.Getter;

import java.util.List;

@Getter
public class MetricsOverviewRepresentation {
    private final long totalCount;
    private final long totalDuration;
    private final long avgDuration;
    private final List<EndpointStatRepresentation> endpoints;

    public MetricsOverviewRepresentation(long totalCount, long totalDuration, List<EndpointStatRepresentation> endpoints) {
        this.totalCount = totalCount;
        this.totalDuration = totalDuration;
        this.avgDuration = totalCount > 0 ? totalDuration / totalCount : 0;
        this.endpoints = endpoints;
    }
}
