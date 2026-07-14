package com.example.phantom.metrics;

import com.example.phantom.exception.ApiException;
import com.example.phantom.exception.ErrorCode;
import com.example.phantom.user.Role;
import com.example.phantom.user.User;
import com.example.phantom.user.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
public class MetricService {

    private static final Long ANONYMOUS = 0L;

    private final MetricRepository metricRepository;
    private final UserRepository userRepository;

    private final Map<MetricKey, long[]> buffer = new ConcurrentHashMap<>();

    public MetricService(MetricRepository metricRepository, UserRepository userRepository) {
        this.metricRepository = metricRepository;
        this.userRepository = userRepository;
    }

    private record MetricKey(Long userId, String method, String endpoint, Integer status) {}

    public void record(Long userId, String method, String endpoint, int status, long duration) {
        MetricKey key = new MetricKey(userId != null ? userId : ANONYMOUS, method, endpoint, status);
        buffer.compute(key, (k, value) -> {
            if (value == null) {
                value = new long[2];
            }
            value[0]++;
            value[1] += duration;
            return value;
        });
    }

    @Scheduled(fixedDelay = 10 * 1000)
    @Transactional
    public void saveBuffer() {
        for (MetricKey key : List.copyOf(buffer.keySet())) {
            long[] value = buffer.remove(key);
            if (value != null && value[0] > 0) {
                metricRepository.upsert(key.userId(), key.method(), key.endpoint(), key.status(), value[0], value[1]);
            }
        }
    }

    public MetricsOverviewRepresentation overview(Long callerId) {
        requireModerator(callerId);
        return overviewFrom(metricRepository.overall(), metricRepository.groupByMethodAndEndpoint());
    }

    public MetricsOverviewRepresentation userDetail(Long callerId, Long targetUserId) {
        requireModerator(callerId);
        return overviewFrom(metricRepository.overallForUser(targetUserId), metricRepository.groupByMethodAndEndpointForUser(targetUserId));
    }

    public List<UserStatRepresentation> users(Long callerId, int page, int size) {
        requireModerator(callerId);
        return metricRepository.groupByUser(PageRequest.of(page, size)).stream()
                .map(this::toUserStat)
                .toList();
    }

    public List<MethodStatRepresentation> endpointDetail(Long callerId, String endpoint) {
        requireModerator(callerId);
        return metricRepository.groupByMethodForEndpoint(endpoint).stream()
                .map(this::toMethodStat)
                .toList();
    }

    @Transactional
    public void wipe(Long callerId) {
        requireOwner(callerId);
        buffer.clear();
        metricRepository.deleteAll();
    }

    private MetricsOverviewRepresentation overviewFrom(List<Object[]> overallRows, List<Object[]> endpointRows) {
        Object[] overall = overallRows.get(0);
        long totalCount = ((Number) overall[0]).longValue();
        long totalDuration = ((Number) overall[1]).longValue();
        return new MetricsOverviewRepresentation(totalCount, totalDuration, avg(totalCount, totalDuration),
                endpointRows.stream().map(this::toEndpointStat).toList());
    }

    private EndpointStatRepresentation toEndpointStat(Object[] row) {
        long count = ((Number) row[2]).longValue();
        long durationSum = ((Number) row[3]).longValue();
        return new EndpointStatRepresentation((String) row[0], (String) row[1], count, durationSum, avg(count, durationSum));
    }

    private UserStatRepresentation toUserStat(Object[] row) {
        long count = ((Number) row[1]).longValue();
        long durationSum = ((Number) row[2]).longValue();
        return new UserStatRepresentation((Long) row[0], count, durationSum, avg(count, durationSum));
    }

    private MethodStatRepresentation toMethodStat(Object[] row) {
        long count = ((Number) row[1]).longValue();
        long durationSum = ((Number) row[2]).longValue();
        return new MethodStatRepresentation((String) row[0], count, durationSum, avg(count, durationSum));
    }

    private static long avg(long count, long durationSum) {
        return count > 0 ? durationSum / count : 0;
    }

    private void requireModerator(Long userId) {
        if (!getRole(userId).getChatModeratorAccess()) {
            throw new ApiException(ErrorCode.NO_PERMISSION);
        }
    }

    private void requireOwner(Long userId) {
        if (!getRole(userId).getOwnerAccess()) {
            throw new ApiException(ErrorCode.NO_PERMISSION);
        }
    }

    private Role getRole(Long userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.NOT_AUTHENTICATED));
        return user.getRole();
    }
}
