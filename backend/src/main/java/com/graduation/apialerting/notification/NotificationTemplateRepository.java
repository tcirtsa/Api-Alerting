package com.graduation.apialerting.notification;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface NotificationTemplateRepository extends JpaRepository<NotificationTemplateEntity, Long> {
    Optional<NotificationTemplateEntity> findFirstByEventTypeAndEnabledTrueOrderByIdDesc(NotificationEventType eventType);
}
