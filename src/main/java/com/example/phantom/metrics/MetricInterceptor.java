package com.example.phantom.metrics;

import com.example.phantom.jwt.JwtTokenProvider;
import com.example.phantom.jwt.JwtTokenResolveService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import java.time.Instant;

@Component
public class MetricInterceptor implements HandlerInterceptor {

    private static final String START_ATTRIBUTE = "metricsStartNanos";

    private final JwtTokenProvider jwtTokenProvider;
    private final JwtTokenResolveService jwtTokenResolveService;
    private final MetricService metricService;

    public MetricInterceptor(JwtTokenProvider jwtTokenProvider, JwtTokenResolveService jwtTokenResolveService, MetricService metricService) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.jwtTokenResolveService = jwtTokenResolveService;
        this.metricService = metricService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        request.setAttribute(START_ATTRIBUTE, System.nanoTime());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        Object start = request.getAttribute(START_ATTRIBUTE);
        if (start == null) {
            return;
        }

        long duration = System.nanoTime() - (Long)start;

        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        String endpoint = pattern != null ? pattern.toString() : request.getRequestURI();

        Long userId = null;
        String token = jwtTokenResolveService.resolve(request);
        if (token != null) {
            userId = jwtTokenProvider.getUserIdFromToken(token).orElse(null);
        }

        metricService.record(userId, request.getMethod(), endpoint, response.getStatus(), duration);
    }
}
