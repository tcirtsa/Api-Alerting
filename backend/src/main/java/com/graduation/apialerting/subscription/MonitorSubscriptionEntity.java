package com.graduation.apialerting.subscription;

import com.graduation.apialerting.ignore.MatchType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

@Getter
@Setter
@Entity
@Table(name = "monitor_subscription")
public class MonitorSubscriptionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "service_name", nullable = false, length = 128)
    private String serviceName;

    @Column(name = "environment", nullable = false, length = 64)
    private String environment;

    @Column(name = "route_pattern", length = 512)
    private String routePattern;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_type", nullable = false, length = 16)
    private MatchType matchType = MatchType.PREFIX;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "snoozed_until")
    private Instant snoozedUntil;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public boolean matchesRoute(String route) {
        if (route == null || route.isBlank()) {
            return false;
        }

        if (routePattern == null || routePattern.isBlank()) {
            return true;
        }

        if (matchType == MatchType.PREFIX) {
            return route.startsWith(routePattern);
        }

        if (matchType == MatchType.REGEX) {
            try {
                return Pattern.compile(routePattern).matcher(route).find();
            } catch (PatternSyntaxException e) {
                return false;
            }
        }

        return false;
    }
}
