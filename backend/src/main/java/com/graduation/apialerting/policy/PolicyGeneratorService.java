package com.graduation.apialerting.policy;

import com.graduation.apialerting.api.ApiEndpointEntity;
import com.graduation.apialerting.api.ApiEndpointRepository;
import com.graduation.apialerting.subscription.MonitorSubscriptionEntity;
import com.graduation.apialerting.subscription.MonitorSubscriptionRepository;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class PolicyGeneratorService {

    private final PolicyRepository policyRepository;
    private final ApiEndpointRepository apiEndpointRepository;
    private final MonitorSubscriptionRepository monitorSubscriptionRepository;

    public PolicyGeneratorService(
        PolicyRepository policyRepository,
        ApiEndpointRepository apiEndpointRepository,
        MonitorSubscriptionRepository monitorSubscriptionRepository
    ) {
        this.policyRepository = policyRepository;
        this.apiEndpointRepository = apiEndpointRepository;
        this.monitorSubscriptionRepository = monitorSubscriptionRepository;
    }

    public void generateDefaultsForSubscription(Long subscriptionId) {
        MonitorSubscriptionEntity subscription = monitorSubscriptionRepository
            .findById(subscriptionId)
            .orElse(null);
        if (subscription == null || !subscription.isEnabled()) {
            return;
        }

        List<ApiEndpointEntity> endpoints =
            apiEndpointRepository.findByServiceNameAndEnvironment(
                subscription.getServiceName(),
                subscription.getEnvironment()
            );

        for (ApiEndpointEntity endpoint : endpoints) {
            if (endpoint.isIgnored()) {
                continue;
            }
            if (!subscription.matchesRoute(endpoint.getRoute())) {
                continue;
            }
            ensureDefaultPolicies(subscription.getId(), endpoint.getId());
        }
    }

    public void ensureDefaultPolicies(Long subscriptionId, Long apiEndpointId) {
        for (PolicyTemplateType type : PolicyTemplateType.values()) {
            if (
                policyRepository.existsBySubscriptionIdAndApiEndpointIdAndTemplateType(
                    subscriptionId,
                    apiEndpointId,
                    type
                )
            ) {
                continue;
            }

            PolicyEntity policy = new PolicyEntity();
            policy.setSubscriptionId(subscriptionId);
            policy.setApiEndpointId(apiEndpointId);
            policy.setTemplateType(type);
            policy.setEnabled(false);
            policy.setMultiplier(type.getDefaultMultiplier());
            policy.setMinSampleCount(type.getDefaultMinSampleCount());
            policy.setCooldownSeconds(type.getDefaultCooldownSeconds());
            policyRepository.save(policy);
        }
    }
}
