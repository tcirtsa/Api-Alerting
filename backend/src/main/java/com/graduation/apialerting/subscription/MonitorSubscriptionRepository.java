package com.graduation.apialerting.subscription;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MonitorSubscriptionRepository extends JpaRepository<MonitorSubscriptionEntity, Long> {
    List<MonitorSubscriptionEntity> findByServiceNameAndEnvironment(String serviceName, String environment);

    List<MonitorSubscriptionEntity> findByServiceNameAndEnvironmentAndEnabledTrue(String serviceName, String environment);
}
