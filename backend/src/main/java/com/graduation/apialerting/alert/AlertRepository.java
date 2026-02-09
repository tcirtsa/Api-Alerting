package com.graduation.apialerting.alert;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface AlertRepository extends JpaRepository<AlertEntity, Long> {
    Optional<AlertEntity> findFirstByPolicyIdAndActiveTrueOrderByIdDesc(Long policyId);

    void deleteBySubscriptionId(Long subscriptionId);

    void deleteByApiEndpointId(Long apiEndpointId);

    @Query("""
            select count(a)
            from AlertEntity a, ApiEndpointEntity e
            where a.apiEndpointId = e.id
              and a.lastTriggeredAt >= :start
              and a.lastTriggeredAt < :end
              and (:serviceName is null or :serviceName = '' or e.serviceName = :serviceName)
              and (:environment is null or :environment = '' or e.environment = :environment)
            """)
    long countTriggeredInWindow(
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("serviceName") String serviceName,
            @Param("environment") String environment
    );

    @Query("""
            select count(a)
            from AlertEntity a, ApiEndpointEntity e
            where a.apiEndpointId = e.id
              and a.active = true
              and (:serviceName is null or :serviceName = '' or e.serviceName = :serviceName)
              and (:environment is null or :environment = '' or e.environment = :environment)
            """)
    long countActiveInScope(
            @Param("serviceName") String serviceName,
            @Param("environment") String environment
    );

    Page<AlertEntity> findByLastNotifiedAtIsNotNull(Pageable pageable);
}
