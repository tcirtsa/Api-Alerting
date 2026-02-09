package com.graduation.apialerting.notification;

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
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(
    name = "notification_routing_rule",
    indexes = {
        @Index(
            name = "idx_notification_routing_enabled",
            columnList = "enabled"
        ),
        @Index(
            name = "idx_notification_routing_channel",
            columnList = "channel_id"
        ),
        @Index(
            name = "idx_notification_routing_scope",
            columnList = "service_name, environment, template_type"
        ),
    }
)
public class NotificationRoutingRuleEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", length = 128)
    private String name;

    @Column(name = "service_name", length = 128)
    private String serviceName;

    @Column(name = "environment", length = 64)
    private String environment;

    @Enumerated(EnumType.STRING)
    @Column(name = "template_type", length = 64)
    private PolicyTemplateType templateType;

    @Column(name = "channel_id", nullable = false)
    private Long channelId;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
