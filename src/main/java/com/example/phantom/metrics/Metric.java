package com.example.phantom.metrics;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "metrics", indexes = {
        @Index(name = "idx_metrics_user_id", columnList = "user_id"),
        @Index(name = "idx_metrics_method", columnList = "method"),
        @Index(name = "idx_metrics_endpoint", columnList = "endpoint"),
        @Index(name = "idx_metrics_status", columnList = "status")
}, uniqueConstraints = {
        @UniqueConstraint(columnNames = {"user_id", "method", "endpoint", "status"})
})
@Getter
@Setter
public class Metric {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column
    private Long userId;

    @Column(nullable = false)
    private String method;

    @Column(nullable = false)
    private String endpoint;

    @Column(nullable = false)
    private Integer status;

    @Column(nullable = false)
    private Long count;

    @Column(nullable = false)
    private Long durationSum;
}
