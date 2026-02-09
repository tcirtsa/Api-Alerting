package com.graduation.apialerting.alert;

import com.graduation.apialerting.policy.PolicyTemplateType;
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
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(
        name = "alert",
        indexes = {
                @Index(name = "idx_alert_status", columnList = "status"),
                @Index(name = "idx_alert_last_triggered", columnList = "last_triggered_at"),
                @Index(name = "idx_alert_policy", columnList = "policy_id")
        }
)
public class AlertEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "policy_id", nullable = false)
    private Long policyId;

    @Column(name = "subscription_id", nullable = false)
    private Long subscriptionId;

    @Column(name = "api_endpoint_id", nullable = false)
    private Long apiEndpointId;

    @Enumerated(EnumType.STRING)
    @Column(name = "template_type", nullable = false, length = 64)
    private PolicyTemplateType templateType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private AlertStatus status = AlertStatus.OPEN;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "title", nullable = false, length = 256)
    private String title;

    @Column(name = "details", length = 2048)
    private String details;

    @Column(name = "details_json", length = 12000)
    private String detailsJson;

    @Column(name = "first_triggered_at", nullable = false)
    private Instant firstTriggeredAt;

    @Column(name = "last_triggered_at", nullable = false)
    private Instant lastTriggeredAt;

    @Column(name = "trigger_count", nullable = false)
    private long triggerCount;

    @Column(name = "last_notified_at")
    private Instant lastNotifiedAt;

    @Column(name = "acked_at")
    private Instant ackedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();
        if (firstTriggeredAt == null) {
            firstTriggeredAt = now;
        }
        if (lastTriggeredAt == null) {
            lastTriggeredAt = now;
        }
    }
}
