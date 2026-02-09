package com.graduation.apialerting.alert;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.graduation.apialerting.api.ApiEndpointEntity;
import com.graduation.apialerting.api.ApiEndpointRepository;
import com.graduation.apialerting.ingest.ApiEventRepository;
import com.graduation.apialerting.notification.NotificationDispatcherService;
import com.graduation.apialerting.policy.PolicyEntity;
import com.graduation.apialerting.policy.PolicyRepository;
import com.graduation.apialerting.policy.PolicyTemplateType;
import com.graduation.apialerting.subscription.MonitorSubscriptionEntity;
import com.graduation.apialerting.subscription.MonitorSubscriptionRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AlertEngineService {

    private static final Logger logger = LoggerFactory.getLogger(
        AlertEngineService.class
    );

    private static final int ERROR_STATUS_CODE_THRESHOLD = 500;
    private static final int CLIENT_ERROR_STATUS_CODE_START = 400;
    private static final int CLIENT_ERROR_STATUS_CODE_END_EXCLUSIVE = 500;
    private static final int RATE_LIMIT_STATUS_CODE = 429;

    private final AlertEngineProperties props;
    private final PolicyRepository policyRepository;
    private final ApiEndpointRepository apiEndpointRepository;
    private final ApiEventRepository apiEventRepository;
    private final AlertRepository alertRepository;
    private final NotificationDispatcherService notificationDispatcherService;
    private final MonitorSubscriptionRepository subscriptionRepository;
    private final ObjectMapper objectMapper;

    public AlertEngineService(
        AlertEngineProperties props,
        PolicyRepository policyRepository,
        MonitorSubscriptionRepository subscriptionRepository,
        ApiEndpointRepository apiEndpointRepository,
        ApiEventRepository apiEventRepository,
        AlertRepository alertRepository,
        NotificationDispatcherService notificationDispatcherService,
        ObjectMapper objectMapper
    ) {
        this.props = props;
        this.policyRepository = policyRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.apiEndpointRepository = apiEndpointRepository;
        this.apiEventRepository = apiEventRepository;
        this.alertRepository = alertRepository;
        this.notificationDispatcherService = notificationDispatcherService;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${alert.engine.fixed-delay-ms:60000}")
    public void scheduledEvaluate() {
        logger.debug("Starting scheduled alert evaluation");
        try {
            evaluateAll();
            logger.debug("Scheduled alert evaluation completed successfully");
        } catch (Exception e) {
            logger.error("Error during scheduled alert evaluation", e);
        }
    }

    @Transactional
    public void evaluateAll() {
        logger.info("Starting alert evaluation for all enabled policies");
        List<PolicyEntity> policies = policyRepository.findByEnabledTrue();
        logger.debug("Found {} enabled policies to evaluate", policies.size());
        Instant now = Instant.now();

        Set<Long> subscriptionIds = policies
            .stream()
            .map(PolicyEntity::getSubscriptionId)
            .collect(Collectors.toSet());
        Map<Long, MonitorSubscriptionEntity> subscriptions =
            subscriptionRepository
                .findAllById(subscriptionIds)
                .stream()
                .collect(
                    Collectors.toMap(
                        MonitorSubscriptionEntity::getId,
                        Function.identity()
                    )
                );

        Map<AlertGroupKey, List<NotificationCandidate>> pendingNotifications =
            new LinkedHashMap<>();

        for (PolicyEntity policy : policies) {
            MonitorSubscriptionEntity subscription = subscriptions.get(
                policy.getSubscriptionId()
            );
            if (subscription == null || !subscription.isEnabled()) {
                resolveIfActive(policy.getId(), now);
                continue;
            }

            ApiEndpointEntity endpoint = apiEndpointRepository
                .findById(policy.getApiEndpointId())
                .orElse(null);
            if (endpoint == null || endpoint.isIgnored()) {
                resolveIfActive(policy.getId(), now);
                continue;
            }

            EvaluationResult result = evaluatePolicy(policy, endpoint, now);
            if (result.triggered) {
                AlertEntity alert = upsertActiveAlert(
                    policy,
                    endpoint,
                    subscription,
                    now,
                    result.title,
                    result.details,
                    result.detailsJson
                );
                if (shouldNotify(alert, policy, subscription, now)) {
                    AlertGroupKey key = new AlertGroupKey(
                        alert.getSubscriptionId(),
                        alert.getApiEndpointId()
                    );
                    pendingNotifications
                        .computeIfAbsent(key, k -> new ArrayList<>())
                        .add(
                            new NotificationCandidate(alert, policy, endpoint)
                        );
                }
            } else {
                resolveIfActive(policy.getId(), now);
            }
        }

        dispatchNotifications(pendingNotifications, now);
    }

    private EvaluationResult evaluatePolicy(
        PolicyEntity policy,
        ApiEndpointEntity endpoint,
        Instant now
    ) {
        PolicyTemplateType type = policy.getTemplateType();

        if (type == PolicyTemplateType.ERROR_RATE_SPIKE) {
            return evalErrorRateSpike(policy, endpoint, now);
        }

        if (type == PolicyTemplateType.CLIENT_ERROR_RATE_SPIKE) {
            return evalClientErrorRateSpike(policy, endpoint, now);
        }

        if (type == PolicyTemplateType.RATE_LIMIT_SPIKE) {
            return evalRateLimitSpike(policy, endpoint, now);
        }

        if (type == PolicyTemplateType.LATENCY_REGRESSION) {
            return evalLatencyRegression(policy, endpoint, now);
        }

        if (type == PolicyTemplateType.NO_TRAFFIC) {
            return evalNoTraffic(policy, endpoint, now);
        }

        if (type == PolicyTemplateType.TRAFFIC_SPIKE) {
            return evalTrafficSpike(policy, endpoint, now);
        }

        if (type == PolicyTemplateType.TRAFFIC_DROP) {
            return evalTrafficDrop(policy, endpoint, now);
        }

        return EvaluationResult.notTriggered();
    }

    private EvaluationResult evalErrorRateSpike(
        PolicyEntity policy,
        ApiEndpointEntity endpoint,
        Instant now
    ) {
        int currentWindowSeconds = resolveCurrentWindowSeconds(policy);
        int baselineWindowSeconds = resolveBaselineWindowSeconds(policy);
        TimeWindows w = buildWindows(
            now,
            currentWindowSeconds,
            baselineWindowSeconds
        );

        long baselineTotal = countTotal(
            endpoint,
            w.baselineStart,
            w.baselineEnd
        );
        if (baselineTotal < policy.getMinSampleCount()) {
            return EvaluationResult.notTriggered();
        }

        long currentTotal = countTotal(endpoint, w.currentStart, w.currentEnd);
        if (currentTotal < policy.getMinSampleCount()) {
            return EvaluationResult.notTriggered();
        }

        long baselineErrors = countErrors(
            endpoint,
            w.baselineStart,
            w.baselineEnd
        );
        long currentErrors = countErrors(
            endpoint,
            w.currentStart,
            w.currentEnd
        );

        double baselineRate =
            baselineTotal == 0
                ? 0.0
                : (double) baselineErrors / (double) baselineTotal;
        double currentRate =
            currentTotal == 0
                ? 0.0
                : (double) currentErrors / (double) currentTotal;

        boolean triggered =
            currentErrors > 0 &&
            currentRate > baselineRate * policy.getMultiplier();

        if (!triggered) {
            return EvaluationResult.notTriggered();
        }

        String title = String.format(
            "[%s] 错误率突增 %s %s",
            endpoint.getServiceName(),
            endpoint.getHttpMethod(),
            endpoint.getRoute()
        );
        String details = String.format(
            "baselineErrors=%d baselineTotal=%d baselineRate=%.4f currentErrors=%d currentTotal=%d currentRate=%.4f multiplier=%.2f currentWindowSeconds=%d baselineWindowSeconds=%d",
            baselineErrors,
            baselineTotal,
            baselineRate,
            currentErrors,
            currentTotal,
            currentRate,
            policy.getMultiplier(),
            currentWindowSeconds,
            baselineWindowSeconds
        );
        Map<String, Object> detailData = new LinkedHashMap<>();
        detailData.put("baselineErrors", baselineErrors);
        detailData.put("baselineTotal", baselineTotal);
        detailData.put("baselineRate", baselineRate);
        detailData.put("currentErrors", currentErrors);
        detailData.put("currentTotal", currentTotal);
        detailData.put("currentRate", currentRate);
        detailData.put("multiplier", policy.getMultiplier());
        detailData.put("currentWindowSeconds", currentWindowSeconds);
        detailData.put("baselineWindowSeconds", baselineWindowSeconds);
        addWindowDetails(detailData, w);
        return EvaluationResult.triggered(
            title,
            details,
            buildDetailsJson(detailData)
        );
    }

    private EvaluationResult evalClientErrorRateSpike(
        PolicyEntity policy,
        ApiEndpointEntity endpoint,
        Instant now
    ) {
        int currentWindowSeconds = resolveCurrentWindowSeconds(policy);
        int baselineWindowSeconds = resolveBaselineWindowSeconds(policy);
        TimeWindows w = buildWindows(
            now,
            currentWindowSeconds,
            baselineWindowSeconds
        );

        long baselineTotal = countTotal(
            endpoint,
            w.baselineStart,
            w.baselineEnd
        );
        if (baselineTotal < policy.getMinSampleCount()) {
            return EvaluationResult.notTriggered();
        }

        long currentTotal = countTotal(endpoint, w.currentStart, w.currentEnd);
        if (currentTotal < policy.getMinSampleCount()) {
            return EvaluationResult.notTriggered();
        }

        long baselineErrors = countStatusCodeRange(
            endpoint,
            w.baselineStart,
            w.baselineEnd,
            CLIENT_ERROR_STATUS_CODE_START,
            CLIENT_ERROR_STATUS_CODE_END_EXCLUSIVE
        );
        long currentErrors = countStatusCodeRange(
            endpoint,
            w.currentStart,
            w.currentEnd,
            CLIENT_ERROR_STATUS_CODE_START,
            CLIENT_ERROR_STATUS_CODE_END_EXCLUSIVE
        );

        double baselineRate =
            baselineTotal == 0
                ? 0.0
                : (double) baselineErrors / (double) baselineTotal;
        double currentRate =
            currentTotal == 0
                ? 0.0
                : (double) currentErrors / (double) currentTotal;

        boolean triggered =
            currentErrors > 0 &&
            currentRate > baselineRate * policy.getMultiplier();
        if (!triggered) {
            return EvaluationResult.notTriggered();
        }

        String title = String.format(
            "[%s] 4xx 错误率突增 %s %s",
            endpoint.getServiceName(),
            endpoint.getHttpMethod(),
            endpoint.getRoute()
        );
        String details = String.format(
            "baseline4xx=%d baselineTotal=%d baselineRate=%.4f current4xx=%d currentTotal=%d currentRate=%.4f multiplier=%.2f currentWindowSeconds=%d baselineWindowSeconds=%d",
            baselineErrors,
            baselineTotal,
            baselineRate,
            currentErrors,
            currentTotal,
            currentRate,
            policy.getMultiplier(),
            currentWindowSeconds,
            baselineWindowSeconds
        );
        Map<String, Object> detailData = new LinkedHashMap<>();
        detailData.put("baseline4xx", baselineErrors);
        detailData.put("baselineTotal", baselineTotal);
        detailData.put("baselineRate", baselineRate);
        detailData.put("current4xx", currentErrors);
        detailData.put("currentTotal", currentTotal);
        detailData.put("currentRate", currentRate);
        detailData.put("multiplier", policy.getMultiplier());
        detailData.put("currentWindowSeconds", currentWindowSeconds);
        detailData.put("baselineWindowSeconds", baselineWindowSeconds);
        addWindowDetails(detailData, w);
        return EvaluationResult.triggered(
            title,
            details,
            buildDetailsJson(detailData)
        );
    }

    private EvaluationResult evalRateLimitSpike(
        PolicyEntity policy,
        ApiEndpointEntity endpoint,
        Instant now
    ) {
        int currentWindowSeconds = resolveCurrentWindowSeconds(policy);
        int baselineWindowSeconds = resolveBaselineWindowSeconds(policy);
        TimeWindows w = buildWindows(
            now,
            currentWindowSeconds,
            baselineWindowSeconds
        );

        long baselineTotal = countTotal(
            endpoint,
            w.baselineStart,
            w.baselineEnd
        );
        if (baselineTotal < policy.getMinSampleCount()) {
            return EvaluationResult.notTriggered();
        }

        long currentTotal = countTotal(endpoint, w.currentStart, w.currentEnd);
        if (currentTotal < policy.getMinSampleCount()) {
            return EvaluationResult.notTriggered();
        }

        long baselineCount = countStatusCode(
            endpoint,
            w.baselineStart,
            w.baselineEnd,
            RATE_LIMIT_STATUS_CODE
        );
        long currentCount = countStatusCode(
            endpoint,
            w.currentStart,
            w.currentEnd,
            RATE_LIMIT_STATUS_CODE
        );

        double baselineRate =
            baselineTotal == 0
                ? 0.0
                : (double) baselineCount / (double) baselineTotal;
        double currentRate =
            currentTotal == 0
                ? 0.0
                : (double) currentCount / (double) currentTotal;

        boolean triggered =
            currentCount > 0 &&
            currentRate > baselineRate * policy.getMultiplier();
        if (!triggered) {
            return EvaluationResult.notTriggered();
        }

        String title = String.format(
            "[%s] 429 限流突增 %s %s",
            endpoint.getServiceName(),
            endpoint.getHttpMethod(),
            endpoint.getRoute()
        );
        String details = String.format(
            "baseline429=%d baselineTotal=%d baselineRate=%.4f current429=%d currentTotal=%d currentRate=%.4f multiplier=%.2f currentWindowSeconds=%d baselineWindowSeconds=%d",
            baselineCount,
            baselineTotal,
            baselineRate,
            currentCount,
            currentTotal,
            currentRate,
            policy.getMultiplier(),
            currentWindowSeconds,
            baselineWindowSeconds
        );
        Map<String, Object> detailData = new LinkedHashMap<>();
        detailData.put("baseline429", baselineCount);
        detailData.put("baselineTotal", baselineTotal);
        detailData.put("baselineRate", baselineRate);
        detailData.put("current429", currentCount);
        detailData.put("currentTotal", currentTotal);
        detailData.put("currentRate", currentRate);
        detailData.put("multiplier", policy.getMultiplier());
        detailData.put("currentWindowSeconds", currentWindowSeconds);
        detailData.put("baselineWindowSeconds", baselineWindowSeconds);
        addWindowDetails(detailData, w);
        return EvaluationResult.triggered(
            title,
            details,
            buildDetailsJson(detailData)
        );
    }

    private EvaluationResult evalLatencyRegression(
        PolicyEntity policy,
        ApiEndpointEntity endpoint,
        Instant now
    ) {
        int currentWindowSeconds = resolveCurrentWindowSeconds(policy);
        int baselineWindowSeconds = resolveBaselineWindowSeconds(policy);
        TimeWindows w = buildWindows(
            now,
            currentWindowSeconds,
            baselineWindowSeconds
        );

        long baselineTotal = countTotal(
            endpoint,
            w.baselineStart,
            w.baselineEnd
        );
        if (baselineTotal < policy.getMinSampleCount()) {
            return EvaluationResult.notTriggered();
        }

        long currentTotal = countTotal(endpoint, w.currentStart, w.currentEnd);
        if (currentTotal < policy.getMinSampleCount()) {
            return EvaluationResult.notTriggered();
        }

        Double baselineAvg = apiEventRepository.avgLatencyMs(
            endpoint.getServiceName(),
            endpoint.getEnvironment(),
            endpoint.getHttpMethod(),
            endpoint.getRoute(),
            w.baselineStart,
            w.baselineEnd
        );
        Double currentAvg = apiEventRepository.avgLatencyMs(
            endpoint.getServiceName(),
            endpoint.getEnvironment(),
            endpoint.getHttpMethod(),
            endpoint.getRoute(),
            w.currentStart,
            w.currentEnd
        );

        if (
            baselineAvg == null ||
            baselineAvg <= 0 ||
            currentAvg == null ||
            currentAvg <= 0
        ) {
            return EvaluationResult.notTriggered();
        }

        boolean triggered = currentAvg > baselineAvg * policy.getMultiplier();
        if (!triggered) {
            return EvaluationResult.notTriggered();
        }

        String title = String.format(
            "[%s] 延迟回归 %s %s",
            endpoint.getServiceName(),
            endpoint.getHttpMethod(),
            endpoint.getRoute()
        );
        String details = String.format(
            "baselineAvgMs=%.2f currentAvgMs=%.2f multiplier=%.2f currentWindowSeconds=%d baselineWindowSeconds=%d",
            baselineAvg,
            currentAvg,
            policy.getMultiplier(),
            currentWindowSeconds,
            baselineWindowSeconds
        );
        Map<String, Object> detailData = new LinkedHashMap<>();
        detailData.put("baselineAvgMs", baselineAvg);
        detailData.put("currentAvgMs", currentAvg);
        detailData.put("multiplier", policy.getMultiplier());
        detailData.put("currentWindowSeconds", currentWindowSeconds);
        detailData.put("baselineWindowSeconds", baselineWindowSeconds);
        addWindowDetails(detailData, w);
        return EvaluationResult.triggered(
            title,
            details,
            buildDetailsJson(detailData)
        );
    }

    private EvaluationResult evalNoTraffic(
        PolicyEntity policy,
        ApiEndpointEntity endpoint,
        Instant now
    ) {
        int noTrafficWindowSeconds = resolveNoTrafficWindowSeconds(policy);
        int baselineWindowSeconds = resolveBaselineWindowSeconds(policy);
        TimeWindows w = buildWindows(
            now,
            noTrafficWindowSeconds,
            baselineWindowSeconds
        );

        long baselineTotal = countTotal(
            endpoint,
            w.baselineStart,
            w.baselineEnd
        );
        if (baselineTotal < policy.getMinSampleCount()) {
            return EvaluationResult.notTriggered();
        }

        long currentTotal = countTotal(endpoint, w.currentStart, w.currentEnd);
        boolean triggered = currentTotal == 0;
        if (!triggered) {
            return EvaluationResult.notTriggered();
        }

        String title = String.format(
            "[%s] 无流量/断流 %s %s",
            endpoint.getServiceName(),
            endpoint.getHttpMethod(),
            endpoint.getRoute()
        );
        String details = String.format(
            "baselineTotal=%d currentTotal=%d noTrafficWindowSeconds=%d baselineWindowSeconds=%d",
            baselineTotal,
            currentTotal,
            noTrafficWindowSeconds,
            baselineWindowSeconds
        );
        Map<String, Object> detailData = new LinkedHashMap<>();
        detailData.put("baselineTotal", baselineTotal);
        detailData.put("currentTotal", currentTotal);
        detailData.put("noTrafficWindowSeconds", noTrafficWindowSeconds);
        detailData.put("baselineWindowSeconds", baselineWindowSeconds);
        addWindowDetails(detailData, w);
        return EvaluationResult.triggered(
            title,
            details,
            buildDetailsJson(detailData)
        );
    }

    private EvaluationResult evalTrafficSpike(
        PolicyEntity policy,
        ApiEndpointEntity endpoint,
        Instant now
    ) {
        int currentWindowSeconds = resolveCurrentWindowSeconds(policy);
        int baselineWindowSeconds = resolveBaselineWindowSeconds(policy);
        TimeWindows w = buildWindows(
            now,
            currentWindowSeconds,
            baselineWindowSeconds
        );

        long baselineTotal = countTotal(
            endpoint,
            w.baselineStart,
            w.baselineEnd
        );
        if (baselineTotal < policy.getMinSampleCount()) {
            return EvaluationResult.notTriggered();
        }

        long currentTotal = countTotal(endpoint, w.currentStart, w.currentEnd);
        if (currentTotal < policy.getMinSampleCount()) {
            return EvaluationResult.notTriggered();
        }

        double baselineRps =
            (double) baselineTotal / (double) baselineWindowSeconds;
        double currentRps =
            (double) currentTotal / (double) currentWindowSeconds;

        boolean triggered = currentRps > baselineRps * policy.getMultiplier();
        if (!triggered) {
            return EvaluationResult.notTriggered();
        }

        String title = String.format(
            "[%s] 异常流量突增 %s %s",
            endpoint.getServiceName(),
            endpoint.getHttpMethod(),
            endpoint.getRoute()
        );
        String details = String.format(
            "baselineTotal=%d baselineRps=%.4f currentTotal=%d currentRps=%.4f multiplier=%.2f currentWindowSeconds=%d baselineWindowSeconds=%d",
            baselineTotal,
            baselineRps,
            currentTotal,
            currentRps,
            policy.getMultiplier(),
            currentWindowSeconds,
            baselineWindowSeconds
        );
        Map<String, Object> detailData = new LinkedHashMap<>();
        detailData.put("baselineTotal", baselineTotal);
        detailData.put("baselineRps", baselineRps);
        detailData.put("currentTotal", currentTotal);
        detailData.put("currentRps", currentRps);
        detailData.put("multiplier", policy.getMultiplier());
        detailData.put("currentWindowSeconds", currentWindowSeconds);
        detailData.put("baselineWindowSeconds", baselineWindowSeconds);
        addWindowDetails(detailData, w);
        return EvaluationResult.triggered(
            title,
            details,
            buildDetailsJson(detailData)
        );
    }

    private EvaluationResult evalTrafficDrop(
        PolicyEntity policy,
        ApiEndpointEntity endpoint,
        Instant now
    ) {
        int currentWindowSeconds = resolveCurrentWindowSeconds(policy);
        int baselineWindowSeconds = resolveBaselineWindowSeconds(policy);
        TimeWindows w = buildWindows(
            now,
            currentWindowSeconds,
            baselineWindowSeconds
        );

        long baselineTotal = countTotal(
            endpoint,
            w.baselineStart,
            w.baselineEnd
        );
        if (baselineTotal < policy.getMinSampleCount()) {
            return EvaluationResult.notTriggered();
        }

        long currentTotal = countTotal(endpoint, w.currentStart, w.currentEnd);
        if (currentTotal == 0) {
            return EvaluationResult.notTriggered();
        }

        double baselineRps =
            (double) baselineTotal / (double) baselineWindowSeconds;
        double currentRps =
            (double) currentTotal / (double) currentWindowSeconds;

        boolean triggered = currentRps < baselineRps * policy.getMultiplier();
        if (!triggered) {
            return EvaluationResult.notTriggered();
        }

        String title = String.format(
            "[%s] 异常流量骤降 %s %s",
            endpoint.getServiceName(),
            endpoint.getHttpMethod(),
            endpoint.getRoute()
        );
        String details = String.format(
            "baselineTotal=%d baselineRps=%.4f currentTotal=%d currentRps=%.4f multiplier=%.2f currentWindowSeconds=%d baselineWindowSeconds=%d",
            baselineTotal,
            baselineRps,
            currentTotal,
            currentRps,
            policy.getMultiplier(),
            currentWindowSeconds,
            baselineWindowSeconds
        );
        Map<String, Object> detailData = new LinkedHashMap<>();
        detailData.put("baselineTotal", baselineTotal);
        detailData.put("baselineRps", baselineRps);
        detailData.put("currentTotal", currentTotal);
        detailData.put("currentRps", currentRps);
        detailData.put("multiplier", policy.getMultiplier());
        detailData.put("currentWindowSeconds", currentWindowSeconds);
        detailData.put("baselineWindowSeconds", baselineWindowSeconds);
        addWindowDetails(detailData, w);
        return EvaluationResult.triggered(
            title,
            details,
            buildDetailsJson(detailData)
        );
    }

    private long countTotal(
        ApiEndpointEntity endpoint,
        Instant start,
        Instant end
    ) {
        return apiEventRepository.countByServiceNameAndEnvironmentAndHttpMethodAndRouteAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(
            endpoint.getServiceName(),
            endpoint.getEnvironment(),
            endpoint.getHttpMethod(),
            endpoint.getRoute(),
            start,
            end
        );
    }

    private long countErrors(
        ApiEndpointEntity endpoint,
        Instant start,
        Instant end
    ) {
        return apiEventRepository.countByServiceNameAndEnvironmentAndHttpMethodAndRouteAndOccurredAtGreaterThanEqualAndOccurredAtLessThanAndStatusCodeGreaterThanEqual(
            endpoint.getServiceName(),
            endpoint.getEnvironment(),
            endpoint.getHttpMethod(),
            endpoint.getRoute(),
            start,
            end,
            ERROR_STATUS_CODE_THRESHOLD
        );
    }

    private long countStatusCodeRange(
        ApiEndpointEntity endpoint,
        Instant start,
        Instant end,
        int statusCodeStart,
        int statusCodeEndExclusive
    ) {
        return apiEventRepository.countByServiceNameAndEnvironmentAndHttpMethodAndRouteAndOccurredAtGreaterThanEqualAndOccurredAtLessThanAndStatusCodeGreaterThanEqualAndStatusCodeLessThan(
            endpoint.getServiceName(),
            endpoint.getEnvironment(),
            endpoint.getHttpMethod(),
            endpoint.getRoute(),
            start,
            end,
            statusCodeStart,
            statusCodeEndExclusive
        );
    }

    private long countStatusCode(
        ApiEndpointEntity endpoint,
        Instant start,
        Instant end,
        int statusCode
    ) {
        return apiEventRepository.countByServiceNameAndEnvironmentAndHttpMethodAndRouteAndOccurredAtGreaterThanEqualAndOccurredAtLessThanAndStatusCode(
            endpoint.getServiceName(),
            endpoint.getEnvironment(),
            endpoint.getHttpMethod(),
            endpoint.getRoute(),
            start,
            end,
            statusCode
        );
    }

    private AlertEntity upsertActiveAlert(
        PolicyEntity policy,
        ApiEndpointEntity endpoint,
        MonitorSubscriptionEntity subscription,
        Instant now,
        String title,
        String details,
        String detailsJson
    ) {
        Optional<AlertEntity> existingOpt =
            alertRepository.findFirstByPolicyIdAndActiveTrueOrderByIdDesc(
                policy.getId()
            );

        if (existingOpt.isPresent()) {
            AlertEntity existing = existingOpt.get();
            existing.setLastTriggeredAt(now);
            existing.setTriggerCount(existing.getTriggerCount() + 1);
            existing.setTitle(title);
            existing.setDetails(details);
            existing.setDetailsJson(detailsJson);
            return alertRepository.save(existing);
        }

        AlertEntity created = new AlertEntity();
        created.setPolicyId(policy.getId());
        created.setSubscriptionId(policy.getSubscriptionId());
        created.setApiEndpointId(policy.getApiEndpointId());
        created.setTemplateType(policy.getTemplateType());
        created.setStatus(AlertStatus.OPEN);
        created.setActive(true);
        created.setTitle(title);
        created.setDetails(details);
        created.setDetailsJson(detailsJson);
        created.setFirstTriggeredAt(now);
        created.setLastTriggeredAt(now);
        created.setTriggerCount(1);
        return alertRepository.save(created);
    }

    private boolean shouldNotify(
        AlertEntity alert,
        PolicyEntity policy,
        MonitorSubscriptionEntity subscription,
        Instant now
    ) {
        if (alert.getStatus() == AlertStatus.ACKED) {
            return false;
        }

        Instant snoozedUntil =
            subscription == null ? null : subscription.getSnoozedUntil();
        if (snoozedUntil != null && snoozedUntil.isAfter(now)) {
            return false;
        }

        int cooldown = policy.getCooldownSeconds();
        Instant lastNotifiedAt = alert.getLastNotifiedAt();
        if (
            lastNotifiedAt != null &&
            cooldown > 0 &&
            lastNotifiedAt.plusSeconds(cooldown).isAfter(now)
        ) {
            return false;
        }

        return true;
    }

    private void dispatchNotifications(
        Map<AlertGroupKey, List<NotificationCandidate>> grouped,
        Instant now
    ) {
        if (grouped.isEmpty()) {
            return;
        }

        for (List<NotificationCandidate> candidates : grouped.values()) {
            if (candidates.isEmpty()) {
                continue;
            }

            if (candidates.size() == 1) {
                NotificationCandidate candidate = candidates.get(0);
                boolean anySent = notificationDispatcherService.dispatchAlert(
                    candidate.alert(),
                    candidate.policy(),
                    candidate.endpoint()
                );
                if (anySent) {
                    candidate.alert().setLastNotifiedAt(now);
                    alertRepository.save(candidate.alert());
                }
                continue;
            }

            List<AlertEntity> alerts = candidates
                .stream()
                .map(NotificationCandidate::alert)
                .toList();
            ApiEndpointEntity endpoint = candidates.get(0).endpoint();
            boolean anySent = notificationDispatcherService.dispatchAlertBatch(
                alerts,
                endpoint
            );
            if (anySent) {
                for (AlertEntity alert : alerts) {
                    alert.setLastNotifiedAt(now);
                }
                alertRepository.saveAll(alerts);
            }
        }
    }

    private void resolveIfActive(Long policyId, Instant now) {
        Optional<AlertEntity> existingOpt =
            alertRepository.findFirstByPolicyIdAndActiveTrueOrderByIdDesc(
                policyId
            );
        if (existingOpt.isEmpty()) {
            return;
        }

        AlertEntity existing = existingOpt.get();
        existing.setActive(false);
        existing.setStatus(AlertStatus.RESOLVED);
        existing.setResolvedAt(now);
        alertRepository.save(existing);
    }

    private int resolveCurrentWindowSeconds(PolicyEntity policy) {
        Integer override = policy.getCurrentWindowSeconds();
        return override != null && override > 0
            ? override
            : props.getCurrentWindowSeconds();
    }

    private int resolveBaselineWindowSeconds(PolicyEntity policy) {
        Integer override = policy.getBaselineWindowSeconds();
        return override != null && override > 0
            ? override
            : props.getBaselineWindowSeconds();
    }

    private int resolveNoTrafficWindowSeconds(PolicyEntity policy) {
        Integer override = policy.getNoTrafficWindowSeconds();
        return override != null && override > 0
            ? override
            : props.getNoTrafficWindowSeconds();
    }

    private void addWindowDetails(
        Map<String, Object> detailData,
        TimeWindows w
    ) {
        detailData.put("baselineStart", w.baselineStart());
        detailData.put("baselineEnd", w.baselineEnd());
        detailData.put("currentStart", w.currentStart());
        detailData.put("currentEnd", w.currentEnd());
    }

    private String buildDetailsJson(Map<String, Object> details) {
        if (details == null || details.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(details);
        } catch (Exception e) {
            return null;
        }
    }

    private static TimeWindows buildWindows(
        Instant now,
        int currentWindowSeconds,
        int baselineWindowSeconds
    ) {
        Instant currentStart = now.minusSeconds(currentWindowSeconds);
        Instant baselineEnd = currentStart;
        Instant baselineStart = baselineEnd.minusSeconds(baselineWindowSeconds);
        return new TimeWindows(baselineStart, baselineEnd, currentStart, now);
    }

    private record TimeWindows(
        Instant baselineStart,
        Instant baselineEnd,
        Instant currentStart,
        Instant currentEnd
    ) {}

    private record EvaluationResult(
        boolean triggered,
        String title,
        String details,
        String detailsJson
    ) {
        static EvaluationResult triggered(
            String title,
            String details,
            String detailsJson
        ) {
            return new EvaluationResult(true, title, details, detailsJson);
        }

        static EvaluationResult notTriggered() {
            return new EvaluationResult(false, null, null, null);
        }
    }

    private record AlertGroupKey(Long subscriptionId, Long apiEndpointId) {}

    private record NotificationCandidate(
        AlertEntity alert,
        PolicyEntity policy,
        ApiEndpointEntity endpoint
    ) {}
}
