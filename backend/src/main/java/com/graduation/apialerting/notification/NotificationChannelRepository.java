package com.graduation.apialerting.notification;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationChannelRepository extends JpaRepository<NotificationChannelEntity, Long> {
    List<NotificationChannelEntity> findByEnabledTrue();
}
