package com.example.phantom.metrics;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/metrics")
@Validated
public class MetricController {

    private final MetricService metricService;

    public MetricController(MetricService metricService) {
        this.metricService = metricService;
    }

    @GetMapping
    public MetricsOverviewRepresentation overview(@AuthenticationPrincipal Long userId) {
        return metricService.overview(userId);
    }

    @GetMapping("/users")
    public List<UserStatRepresentation> users(@AuthenticationPrincipal Long userId,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "100") int size) {
        return metricService.users(userId, page, size);
    }

    @GetMapping("/users/{targetUserId}")
    public MetricsOverviewRepresentation userDetail(@AuthenticationPrincipal Long userId, @PathVariable Long targetUserId) {
        return metricService.userDetail(userId, targetUserId);
    }

    @GetMapping("/endpoint")
    public List<MethodStatRepresentation> endpointDetail(@AuthenticationPrincipal Long userId, @RequestParam String endpoint) {
        return metricService.endpointDetail(userId, endpoint);
    }

    @DeleteMapping
    public void wipe(@AuthenticationPrincipal Long userId) {
        metricService.wipe(userId);
    }
}
