package com.example.phantom.metrics;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MetricRepository extends JpaRepository<Metric, Long> {

    @Query("SELECT COALESCE(SUM(m.count), 0), COALESCE(SUM(m.durationSum), 0) FROM Metric m")
    List<Object[]> overall();

    @Query("SELECT COALESCE(SUM(m.count), 0), COALESCE(SUM(m.durationSum), 0) FROM Metric m WHERE m.userId = :userId")
    List<Object[]> overallForUser(@Param("userId") Long userId);

    @Query("SELECT m.method, m.endpoint, SUM(m.count), SUM(m.durationSum) FROM Metric m " +
            "GROUP BY m.method, m.endpoint ORDER BY SUM(m.durationSum) DESC")
    List<Object[]> groupByMethodAndEndpoint();

    @Query("SELECT m.method, m.endpoint, SUM(m.count), SUM(m.durationSum) FROM Metric m WHERE m.userId = :userId " +
            "GROUP BY m.method, m.endpoint ORDER BY SUM(m.durationSum) DESC")
    List<Object[]> groupByMethodAndEndpointForUser(@Param("userId") Long userId);

    @Query("SELECT m.userId, SUM(m.count), SUM(m.durationSum) FROM Metric m " +
            "GROUP BY m.userId ORDER BY SUM(m.durationSum) DESC")
    List<Object[]> groupByUser(Pageable pageable);

    @Query("SELECT m.method, SUM(m.count), SUM(m.durationSum) FROM Metric m WHERE m.endpoint = :endpoint " +
            "GROUP BY m.method ORDER BY SUM(m.durationSum) DESC")
    List<Object[]> groupByMethodForEndpoint(@Param("endpoint") String endpoint);

    @Modifying
    @Query(value = "INSERT INTO metrics (user_id, method, endpoint, status, count, duration_sum) " +
            "VALUES (:userId, :method, :endpoint, :status, :count, :durationSum) " +
            "ON CONFLICT (user_id, method, endpoint, status) " +
            "DO UPDATE SET count = metrics.count + EXCLUDED.count, duration_sum = metrics.duration_sum + EXCLUDED.duration_sum", nativeQuery = true)
    void upsert(@Param("userId") Long userId, @Param("method") String method, @Param("endpoint") String endpoint,
                @Param("status") Integer status, @Param("count") Long count, @Param("durationSum") Long durationSum);
}
