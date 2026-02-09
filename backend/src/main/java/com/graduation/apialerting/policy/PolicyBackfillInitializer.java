package com.graduation.apialerting.policy;

import com.graduation.apialerting.subscription.MonitorSubscriptionEntity;
import com.graduation.apialerting.subscription.MonitorSubscriptionRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class PolicyBackfillInitializer implements ApplicationRunner {

    private final MonitorSubscriptionRepository subscriptionRepository;
    private final PolicyGeneratorService policyGeneratorService;

    public PolicyBackfillInitializer(
            MonitorSubscriptionRepository subscriptionRepository,
            PolicyGeneratorService policyGeneratorService
    ) {
        this.subscriptionRepository = subscriptionRepository;
        this.policyGeneratorService = policyGeneratorService;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<MonitorSubscriptionEntity> subs = subscriptionRepository.findAll();
        for (MonitorSubscriptionEntity sub : subs) {
            if (!sub.isEnabled()) {
                continue;
            }
            policyGeneratorService.generateDefaultsForSubscription(sub.getId());
        }
    }
}
