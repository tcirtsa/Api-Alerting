package com.graduation.apialerting.api;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(
        name = "api_endpoint",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_api_endpoint_key", columnNames = {"service_name", "environment", "http_method", "route"})
        },
        indexes = {
                @Index(name = "idx_api_endpoint_last_seen", columnList = "last_seen_at"),
                @Index(name = "idx_api_endpoint_service", columnList = "service_name")
        }
)
public class ApiEndpointEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "service_name", nullable = false, length = 128)
    private String serviceName;

    @Column(name = "environment", nullable = false, length = 64)
    private String environment;

    @Column(name = "http_method", nullable = false, length = 16)
    private String httpMethod;

    @Column(name = "route", nullable = false, length = 512)
    private String route;

    @Column(name = "ignored", nullable = false)
    private boolean ignored = false;

    @Column(name = "sample_count", nullable = false)
    private long sampleCount = 0;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (lastSeenAt == null) {
            lastSeenAt = now;
        }
    }
}
