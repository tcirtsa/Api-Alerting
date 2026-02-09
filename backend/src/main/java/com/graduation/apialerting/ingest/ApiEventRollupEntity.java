package com.graduation.apialerting.ingest;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(
        name = "api_event_rollup",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_api_event_rollup_bucket",
                        columnNames = {"bucket_type", "bucket_start", "service_name", "environment"}
                )
        },
        indexes = {
                @Index(name = "idx_api_event_rollup_bucket", columnList = "bucket_type,bucket_start"),
                @Index(name = "idx_api_event_rollup_service", columnList = "service_name"),
                @Index(name = "idx_api_event_rollup_env", columnList = "environment")
        }
)
public class ApiEventRollupEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "bucket_type", nullable = false, length = 16)
    private RollupBucketType bucketType;

    @Column(name = "bucket_start", nullable = false)
    private Instant bucketStart;

    @Column(name = "service_name", nullable = false, length = 128)
    private String serviceName;

    @Column(name = "environment", nullable = false, length = 64)
    private String environment;

    @Column(name = "total_events", nullable = false)
    private long totalEvents;

    @Column(name = "count_5xx", nullable = false)
    private long count5xx;

    @Column(name = "count_4xx", nullable = false)
    private long count4xx;

    @Column(name = "count_429", nullable = false)
    private long count429;

    @Column(name = "sum_latency_ms", nullable = false)
    private long sumLatencyMs;

    @Column(name = "latency_count", nullable = false)
    private long latencyCount;
}
