package com.graduation.apialerting.notification;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationRoutingRuleRepository extends JpaRepository<NotificationRoutingRuleEntity, Long> {
    List<NotificationRoutingRuleEntity> findByEnabledTrueOrderByIdDesc();
}
