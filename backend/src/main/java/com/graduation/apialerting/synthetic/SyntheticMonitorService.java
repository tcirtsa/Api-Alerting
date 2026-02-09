package com.graduation.apialerting.synthetic;

import com.graduation.apialerting.api.ApiEndpointEntity;
import com.graduation.apialerting.api.ApiEndpointRepository;
import com.graduation.apialerting.catalog.EnvironmentEntity;
import com.graduation.apialerting.catalog.EnvironmentRepository;
import com.graduation.apialerting.catalog.ServiceEntity;
import com.graduation.apialerting.catalog.ServiceRepository;
import com.graduation.apialerting.ignore.GlobalIgnoreRuleService;
import com.graduation.apialerting.ingest.IngestEventRequest;
import com.graduation.apialerting.ingest.IngestEventResult;
import com.graduation.apialerting.ingest.IngestService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import io.swagger.v3.oas.annotations.media.Schema;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.Base64;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;

@Service
public class SyntheticMonitorService {

    private static final int PROBE_EXCEPTION_STATUS_CODE = 599;
    private static final int REQUEST_BODY_PREVIEW_MAX_LEN = 1024;

    private final SyntheticMonitorProperties props;
    private final EnvironmentRepository environmentRepository;
    private final ServiceRepository serviceRepository;
    private final ApiEndpointRepository apiEndpointRepository;
    private final GlobalIgnoreRuleService globalIgnoreRuleService;
    private final IngestService ingestService;

    private volatile HttpClient httpClient;

    public SyntheticMonitorService(
            SyntheticMonitorProperties props,
            EnvironmentRepository environmentRepository,
            ServiceRepository serviceRepository,
            ApiEndpointRepository apiEndpointRepository,
            GlobalIgnoreRuleService globalIgnoreRuleService,
            IngestService ingestService
    ) {
        this.props = props;
        this.environmentRepository = environmentRepository;
        this.serviceRepository = serviceRepository;
        this.apiEndpointRepository = apiEndpointRepository;
        this.globalIgnoreRuleService = globalIgnoreRuleService;
        this.ingestService = ingestService;

        this.httpClient = buildHttpClient();
    }

    public void refreshHttpClient() {
        this.httpClient = buildHttpClient();
    }

    private HttpClient buildHttpClient() {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(props.getTimeoutMs()))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Scheduled(fixedDelayString = "${synthetic.monitor.fixed-delay-ms:60000}")
    public void scheduledProbe() {
        if (!props.isEnabled()) {
            return;
        }
        probeNow(null, null, null);
    }

    public SyntheticMonitorStatus getStatus() {
        return new SyntheticMonitorStatus(
                Instant.now(),
                props.isEnabled(),
                props.getFixedDelayMs(),
                props.getTimeoutMs(),
                props.getAllowedMethods(),
                props.getBodyMethods(),
                props.isSkipParameterizedRoutes(),
                props.getMaxConcurrency(),
                props.getMinIntervalMs(),
                props.getParameterSampleValue(),
                props.getMaxFailuresToReturn(),
                props.getMaxErrorMessageLength(),
                props.getUserAgent()
        );
    }

    public ProbeRunResult probeNow(String serviceName, String environment) {
        return probeNow(serviceName, environment, null);
    }

    public ProbeRunResult probeNow(String serviceName, String environment, ProbeRequestConfig requestConfig) {
        Instant startedAt = Instant.now();
        long startNanos = System.nanoTime();

        List<String> overrideAllowedMethods = requestConfig != null ? requestConfig.allowedMethods() : null;
        List<String> overrideBodyMethods = requestConfig != null ? requestConfig.bodyMethods() : null;
        Boolean overrideSkipParameterizedRoutes = requestConfig != null ? requestConfig.skipParameterizedRoutes() : null;
        String overrideParameterSampleValue = requestConfig != null ? requestConfig.parameterSampleValue() : null;
        Set<String> allowedMethods = normalizeAllowedMethods(
                overrideAllowedMethods == null || overrideAllowedMethods.isEmpty() ? props.getAllowedMethods() : overrideAllowedMethods
        );
        Set<String> bodyMethods = normalizeAllowedMethods(
                overrideBodyMethods == null || overrideBodyMethods.isEmpty() ? props.getBodyMethods() : overrideBodyMethods
        );

        boolean skipParameterizedRoutes = overrideSkipParameterizedRoutes != null
                ? overrideSkipParameterizedRoutes
                : props.isSkipParameterizedRoutes();
        String parameterSampleValue = overrideParameterSampleValue != null && !overrideParameterSampleValue.isBlank()
                ? overrideParameterSampleValue
                : props.getParameterSampleValue();

        Map<String, String> requestHeaders = sanitizeHeaders(requestConfig != null && requestConfig.headers() != null
                ? requestConfig.headers()
                : props.getDefaultHeaders());
        applyAuthPresetHeaders(requestHeaders);
        String requestBody = requestConfig != null && requestConfig.body() != null
                ? requestConfig.body()
                : props.getDefaultBody();
        String requestBodyPreview = truncate(requestBody, REQUEST_BODY_PREVIEW_MAX_LEN);
        List<String> allowedMethodsSummary = toSortedList(allowedMethods);
        List<String> bodyMethodsSummary = toSortedList(bodyMethods);

        List<ServiceEntity> allServices = serviceRepository.findAll();
        Map<Long, String> serviceIdToName = new HashMap<>();
        for (ServiceEntity s : allServices) {
            serviceIdToName.put(s.getId(), s.getName());
        }

        int environmentsTotal = 0;
        int environmentsProbed = 0;
        int endpointsTotal = 0;
        int endpointsProbed = 0;
        int endpointsSkipped = 0;
        int eventsStored = 0;
        int eventsIgnoredByGlobalRule = 0;

        long totalLatencyMs = 0;
        int latencySamples = 0;

        int failuresTotal = 0;
        boolean failuresTruncated = false;
        List<ProbeFailure> failures = new ArrayList<>();

        List<ProbeTarget> targets = new ArrayList<>();

        List<EnvironmentEntity> envs = environmentRepository.findAll();
        environmentsTotal = envs.size();

        for (EnvironmentEntity env : envs) {
            String baseUrl = env.getBaseUrl();
            if (baseUrl == null || baseUrl.isBlank()) {
                continue;
            }

            String resolvedServiceName = serviceIdToName.get(env.getServiceId());
            if (resolvedServiceName == null || resolvedServiceName.isBlank()) {
                continue;
            }

            if (serviceName != null && !serviceName.isBlank() && !serviceName.equals(resolvedServiceName)) {
                continue;
            }
            if (environment != null && !environment.isBlank() && !environment.equals(env.getName())) {
                continue;
            }

            environmentsProbed++;

            List<ApiEndpointEntity> endpoints = apiEndpointRepository.findByServiceNameAndEnvironment(resolvedServiceName, env.getName());
            for (ApiEndpointEntity endpoint : endpoints) {
                endpointsTotal++;

                if (endpoint.isIgnored()) {
                    endpointsSkipped++;
                    continue;
                }

                if (globalIgnoreRuleService.shouldIgnore(endpoint.getRoute())) {
                    endpointsSkipped++;
                    continue;
                }

                if (props.isSkipParameterizedRoutes() && looksParameterized(endpoint.getRoute())) {
                    endpointsSkipped++;
                    continue;
                }

                String method = normalizeHttpMethod(endpoint.getHttpMethod());
                if (!allowedMethods.contains(method)) {
                    endpointsSkipped++;
                    continue;
                }

                String routePattern = endpoint.getRoute();
                String probeRoute = routePattern;
                if (looksParameterized(routePattern)) {
                    if (skipParameterizedRoutes) {
                        endpointsSkipped++;
                        continue;
                    }
                    probeRoute = fillParameterizedRoute(routePattern, parameterSampleValue);
                }

                String url = buildUrl(baseUrl, probeRoute);
                targets.add(new ProbeTarget(
                        resolvedServiceName,
                        env.getName(),
                        method,
                        routePattern,
                        url
                ));
            }
        }

        int maxConcurrency = Math.max(1, props.getMaxConcurrency());
        SimpleRateLimiter rateLimiter = new SimpleRateLimiter(props.getMinIntervalMs());
        ExecutorService executor = Executors.newFixedThreadPool(maxConcurrency);
        try {
            List<Future<ProbeOutcome>> futures = new ArrayList<>(targets.size());
            for (ProbeTarget t : targets) {
                futures.add(executor.submit(() -> {
                    rateLimiter.acquire();
                    return probe(t.url(), t.httpMethod(), bodyMethods, requestHeaders, requestBody);
                }));
            }

            for (int i = 0; i < targets.size(); i++) {
                ProbeTarget t = targets.get(i);

                ProbeOutcome outcome;
                try {
                    outcome = futures.get(i).get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    outcome = new ProbeOutcome(PROBE_EXCEPTION_STATUS_CODE, 0L, e.getClass().getSimpleName() + ": interrupted", Instant.now());
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause();
                    String msg = cause == null ? "ExecutionException" : cause.getClass().getSimpleName() + ": " + safeMessage(cause);
                    outcome = new ProbeOutcome(PROBE_EXCEPTION_STATUS_CODE, 0L, msg, Instant.now());
                }

                String errorMessage = truncate(outcome.errorMessage(), props.getMaxErrorMessageLength());

                if (outcome.latencyMs() != null) {
                    totalLatencyMs += outcome.latencyMs();
                    latencySamples++;
                }

                IngestEventRequest req = new IngestEventRequest(
                        t.serviceName(),
                        t.environment(),
                        t.httpMethod(),
                        t.routePattern(),
                        outcome.statusCode(),
                        outcome.latencyMs(),
                        errorMessage,
                        outcome.occurredAt()
                );

                IngestEventResult ingestResult = ingestService.ingestEvent(req);

                endpointsProbed++;

                if (ingestResult.stored()) {
                    eventsStored++;
                }
                if (ingestResult.ignoredByGlobalRule()) {
                    eventsIgnoredByGlobalRule++;
                }

                if (isFailure(outcome.statusCode())) {
                    failuresTotal++;
                    if (failures.size() < props.getMaxFailuresToReturn()) {
                        failures.add(new ProbeFailure(
                                t.serviceName(),
                                t.environment(),
                                t.httpMethod(),
                                t.routePattern(),
                                t.url(),
                                outcome.statusCode(),
                                outcome.latencyMs(),
                                errorMessage
                        ));
                    } else {
                        failuresTruncated = true;
                    }
                }
            }
        } finally {
            executor.shutdown();
        }

        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
        Instant finishedAt = Instant.now();

        Double avgLatencyMs = latencySamples > 0 ? (double) totalLatencyMs / latencySamples : null;

        return new ProbeRunResult(
                startedAt,
                finishedAt,
                durationMs,
                environmentsTotal,
                environmentsProbed,
                endpointsTotal,
                endpointsProbed,
                endpointsSkipped,
                eventsStored,
                eventsIgnoredByGlobalRule,
                requestHeaders,
                requestBodyPreview,
                allowedMethodsSummary,
                bodyMethodsSummary,
                skipParameterizedRoutes,
                parameterSampleValue,
                avgLatencyMs,
                failuresTotal,
                failuresTruncated,
                failures
        );
    }

    private String fillParameterizedRoute(String routePattern, String overrideSampleValue) {
        if (routePattern == null) {
            return "";
        }
        String sample = overrideSampleValue;
        if (sample == null || sample.isBlank()) {
            sample = "1";
        }
        return routePattern.replaceAll("\\{[^/}]+\\}", Matcher.quoteReplacement(sample));
    }

    private ProbeOutcome probe(String url, String method, Set<String> bodyMethods, Map<String, String> requestHeaders, String requestBody) {
        Instant occurredAt = Instant.now();
        long startNanos = System.nanoTime();

        Integer statusCode;
        Long latencyMs;
        String errorMessage = null;

        try {
            String normalizedMethod = normalizeHttpMethod(method);
            HttpRequest.BodyPublisher bodyPublisher = HttpRequest.BodyPublishers.noBody();
            if (bodyMethods.contains(normalizedMethod)) {
                if (requestBody != null && !requestBody.isBlank()) {
                    bodyPublisher = HttpRequest.BodyPublishers.ofString(requestBody);
                }
            }

            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofMillis(props.getTimeoutMs()));

            applyHeaders(builder, requestHeaders);
            builder.setHeader("User-Agent", props.getUserAgent());

            HttpRequest request = builder
                    .method(normalizedMethod, bodyPublisher)
                    .build();

            HttpResponse<Void> resp = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            statusCode = resp.statusCode();
        } catch (Exception e) {
            statusCode = PROBE_EXCEPTION_STATUS_CODE;
            errorMessage = e.getClass().getSimpleName() + ": " + safeMessage(e);
        }

        latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);

        return new ProbeOutcome(statusCode, latencyMs, errorMessage, occurredAt);
    }

    private static boolean isFailure(Integer statusCode) {
        if (statusCode == null) {
            return true;
        }
        return statusCode >= 400;
    }

    private static Set<String> normalizeAllowedMethods(List<String> allowedMethods) {
        Set<String> set = new HashSet<>();
        if (allowedMethods == null) {
            return set;
        }
        for (String m : allowedMethods) {
            if (m == null) {
                continue;
            }
            String upper = m.trim().toUpperCase(Locale.ROOT);
            if (!upper.isEmpty()) {
                set.add(upper);
            }
        }
        return set;
    }

    private static String normalizeHttpMethod(String method) {
        if (method == null) {
            return "";
        }
        return method.trim().toUpperCase(Locale.ROOT);
    }

    private static String buildUrl(String baseUrl, String route) {
        String bu = baseUrl == null ? "" : baseUrl.trim();
        if (bu.isEmpty()) {
            return "";
        }
        if (!bu.contains("://")) {
            bu = "http://" + bu;
        }
        if (bu.endsWith("/")) {
            bu = bu.substring(0, bu.length() - 1);
        }

        String r = route == null ? "" : route.trim();
        if (!r.startsWith("/")) {
            r = "/" + r;
        }
        return bu + r;
    }

    private static String truncate(String s, int maxLen) {
        if (s == null) {
            return null;
        }
        if (maxLen <= 0) {
            return "";
        }
        if (s.length() <= maxLen) {
            return s;
        }
        return s.substring(0, maxLen);
    }

    private static String safeMessage(Throwable e) {
        String msg = e.getMessage();
        if (msg == null) {
            return "";
        }
        return msg;
    }

    private static Map<String, String> sanitizeHeaders(Map<String, String> headers) {
        Map<String, String> sanitized = new LinkedHashMap<>();
        if (headers == null || headers.isEmpty()) {
            return sanitized;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (key == null || key.isBlank() || value == null) {
                continue;
            }
            sanitized.put(key.trim(), value);
        }
        return sanitized;
    }

    private static void applyHeaders(HttpRequest.Builder builder, Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (key == null || key.isBlank() || value == null) {
                continue;
            }
            builder.setHeader(key.trim(), value);
        }
    }

    private void applyAuthPresetHeaders(Map<String, String> headers) {
        if (headers == null) {
            return;
        }

        String preset = props.getAuthPreset();
        if (preset == null || preset.isBlank()) {
            return;
        }

        String mode = preset.trim().toUpperCase(Locale.ROOT);
        switch (mode) {
            case "NONE" -> {
                return;
            }
            case "API_KEY" -> {
                String headerName = props.getApiKeyHeaderName();
                String apiKey = props.getApiKeyValue();
                if (headerName == null || headerName.isBlank() || apiKey == null || apiKey.isBlank()) {
                    return;
                }
                String name = headerName.trim();
                if (!headers.containsKey(name)) {
                    headers.put(name, apiKey.trim());
                }
            }
            case "BEARER" -> {
                if (headers.containsKey("Authorization")) {
                    return;
                }
                String token = props.getBearerToken();
                if (token == null || token.isBlank()) {
                    return;
                }
                String trimmed = token.trim();
                String value = trimmed.toLowerCase(Locale.ROOT).startsWith("bearer ")
                        ? trimmed
                        : "Bearer " + trimmed;
                headers.putIfAbsent("Authorization", value);
            }
            case "BASIC" -> {
                if (headers.containsKey("Authorization")) {
                    return;
                }
                String username = props.getBasicUsername();
                String password = props.getBasicPassword();
                if (username == null || username.isBlank() || password == null) {
                    return;
                }
                String raw = username + ":" + password;
                String encoded = Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
                headers.putIfAbsent("Authorization", "Basic " + encoded);
            }
            default -> {
                // Ignore unknown presets
            }
        }
    }

    private static List<String> toSortedList(Set<String> methods) {
        if (methods == null || methods.isEmpty()) {
            return List.of();
        }
        List<String> sorted = new ArrayList<>(methods);
        Collections.sort(sorted);
        return sorted;
    }

    private static boolean looksParameterized(String route) {
        if (route == null) {
            return false;
        }
        String r = route.trim();
        return r.contains("{") && r.contains("}");
    }

    private record ProbeOutcome(
            Integer statusCode,
            Long latencyMs,
            String errorMessage,
            Instant occurredAt
    ) {
    }

    private record ProbeTarget(
            String serviceName,
            String environment,
            String httpMethod,
            String routePattern,
            String url
    ) {
    }

    private static class SimpleRateLimiter {
        private final long minIntervalMs;
        private long nextAllowedAtMs = 0;

        private SimpleRateLimiter(long minIntervalMs) {
            this.minIntervalMs = Math.max(0, minIntervalMs);
        }

        void acquire() {
            if (minIntervalMs <= 0) {
                return;
            }

            long sleepMs;
            synchronized (this) {
                long now = System.currentTimeMillis();
                long scheduled = Math.max(now, nextAllowedAtMs);
                nextAllowedAtMs = scheduled + minIntervalMs;
                sleepMs = scheduled - now;
            }

            if (sleepMs <= 0) {
                return;
            }
            try {
                Thread.sleep(sleepMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Schema(description = "合成探测失败条目")
    public record ProbeFailure(
            @Schema(description = "服务名", example = "order-service") String serviceName,
            @Schema(description = "环境名", example = "prod") String environment,
            @Schema(description = "HTTP 方法", example = "GET") String httpMethod,
            @Schema(description = "路由", example = "/api/orders") String route,
            @Schema(description = "探测 URL", example = "https://api.example.com/api/orders") String url,
            @Schema(description = "状态码（599 表示探测异常）", example = "500") Integer statusCode,
            @Schema(description = "延迟（毫秒，可为空）", example = "120") Long latencyMs,
            @Schema(description = "错误信息（可为空）", example = "connect timeout") String errorMessage
    ) {
    }

    @Schema(description = "合成探测执行结果")
    public record ProbeRunResult(
            @Schema(description = "开始时间") Instant startedAt,
            @Schema(description = "结束时间") Instant finishedAt,
            @Schema(description = "耗时（毫秒）", example = "1234") long durationMs,
            @Schema(description = "环境总数", example = "3") int environmentsTotal,
            @Schema(description = "已探测环境数", example = "2") int environmentsProbed,
            @Schema(description = "端点总数", example = "120") int endpointsTotal,
            @Schema(description = "已探测端点数", example = "80") int endpointsProbed,
            @Schema(description = "跳过端点数", example = "40") int endpointsSkipped,
            @Schema(description = "写入事件数", example = "80") int eventsStored,
            @Schema(description = "被全局忽略规则过滤的事件数", example = "5") int eventsIgnoredByGlobalRule,
            @Schema(description = "本次请求 headers（用于回显）") Map<String, String> requestHeaders,
            @Schema(description = "请求体预览（用于回显）") String requestBodyPreview,
            @Schema(description = "允许方法") List<String> allowedMethods,
            @Schema(description = "允许请求体方法") List<String> bodyMethods,
            @Schema(description = "是否跳过参数化路由", example = "true") boolean skipParameterizedRoutes,
            @Schema(description = "参数采样值", example = "1") String parameterSampleValue,
            @Schema(description = "平均延迟（毫秒，可为空）", example = "12.5") Double avgLatencyMs,
            @Schema(description = "失败总数（可能大于 failures 列表长度）", example = "10") int failuresTotal,
            @Schema(description = "失败列表是否被截断", example = "false") boolean failuresTruncated,
            @Schema(description = "失败样例列表") List<ProbeFailure> failures
    ) {
    }

    @Schema(description = "合成探测请求覆盖配置（仅对本次 probe 生效）")
    public record ProbeRequestConfig(
            @Schema(description = "请求 headers（可选）", example = "{\"Authorization\":\"Bearer ...\"}") Map<String, String> headers,
            @Schema(description = "请求 body（可选）", example = "") String body,
            @Schema(description = "允许方法覆盖（可选）", example = "[\"GET\",\"HEAD\"]") List<String> allowedMethods,
            @Schema(description = "允许请求体方法覆盖（可选）", example = "[\"POST\",\"PUT\"]") List<String> bodyMethods,
            @Schema(description = "是否跳过参数化路由（可选）", example = "true") Boolean skipParameterizedRoutes,
            @Schema(description = "参数采样值（可选）", example = "1") String parameterSampleValue
    ) {
    }
}
