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
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(
    name = "notification_dlq",
    indexes = {
        @Index(name = "idx_notification_dlq_resolved", columnList = "resolved"),
        @Index(
            name = "idx_notification_dlq_channel",
            columnList = "channel_id"
        ),
        @Index(
            name = "idx_notification_dlq_created",
            columnList = "created_at"
        ),
    }
)
public class NotificationDlqEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 64)
    private NotificationEventType eventType;

    @Enumerated(EnumType.STRING)
    @Column(name = "template_type", length = 64)
    private PolicyTemplateType templateType;

    @Column(name = "channel_id")
    private Long channelId;

    @Column(name = "channel_name", length = 128)
    private String channelName;

    @Enumerated(EnumType.STRING)
    @Column(name = "format", nullable = false, length = 16)
    private NotificationTemplateFormat format =
        NotificationTemplateFormat.MARKDOWN;

    @Column(name = "title", length = 512)
    private String title;

    @Column(name = "body", length = 12000)
    private String body;

    @Lob
    @Column(name = "payload")
    private String payload;

    @Column(name = "failure_reason", length = 2048)
    private String failureReason;

    @Column(name = "retry_count", nullable = false)
    private int retryCount = 0;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "resolved", nullable = false)
    private boolean resolved = false;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
