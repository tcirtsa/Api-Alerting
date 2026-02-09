package com.graduation.apialerting.notification;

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
    name = "notification_channel",
    indexes = {
        @Index(
            name = "idx_notification_channel_enabled",
            columnList = "enabled"
        ),
    }
)
public class NotificationChannelEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 32)
    private NotificationChannelType type = NotificationChannelType.WEBHOOK;

    @Column(name = "webhook_url", length = 1024)
    private String webhookUrl;

    @Column(name = "smtp_host", length = 256)
    private String smtpHost;

    @Column(name = "smtp_port")
    private Integer smtpPort;

    @Column(name = "smtp_username", length = 256)
    private String smtpUsername;

    @Column(name = "smtp_password", length = 512)
    private String smtpPassword;

    @Column(name = "smtp_from", length = 256)
    private String smtpFrom;

    @Column(name = "smtp_to", length = 1024)
    private String smtpTo;

    @Column(name = "smtp_use_tls")
    private Boolean smtpUseTls;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "last_success_at")
    private Instant lastSuccessAt;

    @Column(name = "last_failure_at")
    private Instant lastFailureAt;

    @Column(name = "last_failure_reason", length = 2048)
    private String lastFailureReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
