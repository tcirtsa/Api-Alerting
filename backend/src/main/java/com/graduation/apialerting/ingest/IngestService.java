package com.graduation.apialerting.ingest;

import com.graduation.apialerting.api.ApiEndpointEntity;
import com.graduation.apialerting.api.ApiEndpointRepository;
import com.graduation.apialerting.ignore.GlobalIgnoreRuleService;
import com.graduation.apialerting.policy.PolicyGeneratorService;
import com.graduation.apialerting.subscription.MonitorSubscriptionEntity;
import com.graduation.apialerting.subscription.MonitorSubscriptionRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class IngestService {

    private final ApiEventRepository apiEventRepository;
    private final ApiEndpointRepository apiEndpointRepository;
    private final GlobalIgnoreRuleService globalIgnoreRuleService;
    private final MonitorSubscriptionRepository monitorSubscriptionRepository;
    private final PolicyGeneratorService policyGeneratorService;

    public IngestService(
            ApiEventRepository apiEventRepository,
            ApiEndpointRepository apiEndpointRepository,
            GlobalIgnoreRuleService globalIgnoreRuleService,
            MonitorSubscriptionRepository monitorSubscriptionRepository,
            PolicyGeneratorService policyGeneratorService
    ) {
        this.apiEventRepository = apiEventRepository;
        this.apiEndpointRepository = apiEndpointRepository;
        this.globalIgnoreRuleService = globalIgnoreRuleService;
        this.monitorSubscriptionRepository = monitorSubscriptionRepository;
        this.policyGeneratorService = policyGeneratorService;
    }

    public IngestEventResult ingestEvent(IngestEventRequest req) {
        boolean ignored = globalIgnoreRuleService.shouldIgnore(req.route());
        if (ignored) {
            return new IngestEventResult(false, true, null);
        }

        Instant occurredAt = req.occurredAt() != null ? req.occurredAt() : Instant.now();

        ApiEventEntity event = new ApiEventEntity();
        event.setServiceName(req.serviceName());
        event.setEnvironment(req.environment());
        event.setHttpMethod(req.httpMethod().toUpperCase());
        event.setRoute(req.route());
        event.setStatusCode(req.statusCode());
        event.setLatencyMs(req.latencyMs());
        event.setErrorMessage(req.errorMessage());
        event.setOccurredAt(occurredAt);
        apiEventRepository.save(event);

        ApiEndpointEntity endpoint = apiEndpointRepository
                .findByServiceNameAndEnvironmentAndHttpMethodAndRoute(
                        req.serviceName(),
                        req.environment(),
                        req.httpMethod().toUpperCase(),
                        req.route()
                )
                .orElseGet(() -> {
                    ApiEndpointEntity e = new ApiEndpointEntity();
                    e.setServiceName(req.serviceName());
                    e.setEnvironment(req.environment());
                    e.setHttpMethod(req.httpMethod().toUpperCase());
                    e.setRoute(req.route());
                    e.setIgnored(false);
                    e.setSampleCount(0);
                    e.setLastSeenAt(Instant.now());
                    return e;
                });

        endpoint.setLastSeenAt(Instant.now());
        endpoint.setSampleCount(endpoint.getSampleCount() + 1);
        ApiEndpointEntity saved = apiEndpointRepository.save(endpoint);

        if (!saved.isIgnored()) {
            List<MonitorSubscriptionEntity> subs = monitorSubscriptionRepository
                    .findByServiceNameAndEnvironmentAndEnabledTrue(saved.getServiceName(), saved.getEnvironment());
            for (MonitorSubscriptionEntity sub : subs) {
                if (!sub.matchesRoute(saved.getRoute())) {
                    continue;
                }
                policyGeneratorService.ensureDefaultPolicies(sub.getId(), saved.getId());
            }
        }

        return new IngestEventResult(true, false, saved.getId());
    }
}
