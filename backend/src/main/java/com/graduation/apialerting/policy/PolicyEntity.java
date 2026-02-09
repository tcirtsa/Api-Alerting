package com.graduation.apialerting.policy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
        name = "policy",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_policy_sub_api_template",
                        columnNames = {"subscription_id", "api_endpoint_id", "template_type"}
                )
        },
        indexes = {
                @Index(name = "idx_policy_subscription", columnList = "subscription_id"),
                @Index(name = "idx_policy_api", columnList = "api_endpoint_id")
        }
)
public class PolicyEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "subscription_id", nullable = false)
    private Long subscriptionId;

    @Column(name = "api_endpoint_id", nullable = false)
    private Long apiEndpointId;

    @Enumerated(EnumType.STRING)
    @Column(name = "template_type", nullable = false, length = 64)
    private PolicyTemplateType templateType;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "multiplier", nullable = false)
    private double multiplier;

    @Column(name = "min_sample_count", nullable = false)
    private int minSampleCount;

    @Column(name = "cooldown_seconds", nullable = false)
    private int cooldownSeconds;

    @Column(name = "current_window_seconds")
    private Integer currentWindowSeconds;

    @Column(name = "baseline_window_seconds")
    private Integer baselineWindowSeconds;

    @Column(name = "no_traffic_window_seconds")
    private Integer noTrafficWindowSeconds;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
