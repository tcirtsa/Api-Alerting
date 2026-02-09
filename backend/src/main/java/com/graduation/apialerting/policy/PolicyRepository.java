package com.graduation.apialerting.policy;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PolicyRepository extends JpaRepository<PolicyEntity, Long> {
    List<PolicyEntity> findBySubscriptionId(Long subscriptionId);

    List<PolicyEntity> findByEnabledTrue();

    void deleteBySubscriptionId(Long subscriptionId);

    void deleteByApiEndpointId(Long apiEndpointId);

    boolean existsBySubscriptionIdAndApiEndpointIdAndTemplateType(Long subscriptionId, Long apiEndpointId, PolicyTemplateType templateType);
}
