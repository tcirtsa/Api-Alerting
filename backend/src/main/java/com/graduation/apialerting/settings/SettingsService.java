package com.graduation.apialerting.settings;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.graduation.apialerting.alert.AlertEngineProperties;
import com.graduation.apialerting.ingest.ApiEventRollupProperties;
import com.graduation.apialerting.ops.ApiEventRetentionProperties;
import com.graduation.apialerting.synthetic.SyntheticMonitorProperties;
import com.graduation.apialerting.synthetic.SyntheticMonitorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static com.graduation.apialerting.settings.SettingsModels.*;

@Service
public class SettingsService {

    public static final String KEY_ALERT_ENGINE = "alert-engine";
    public static final String KEY_SYNTHETIC_MONITOR = "synthetic-monitor";
    public static final String KEY_API_EVENT_RETENTION = "api-event-retention";
    public static final String KEY_API_EVENT_ROLLUP = "api-event-rollup";
    public static final String KEY_CUSTOM_CSS = "custom-css";

    private static final Logger log = LoggerFactory.getLogger(SettingsService.class);

    private final SettingsRepository repository;
    private final ObjectMapper objectMapper;
    private final AlertEngineProperties alertEngineProperties;
    private final SyntheticMonitorProperties syntheticMonitorProperties;
    private final ApiEventRetentionProperties retentionProperties;
    private final ApiEventRollupProperties rollupProperties;
    private final SyntheticMonitorService syntheticMonitorService;

    private String customCss = "";

    public SettingsService(
            SettingsRepository repository,
            ObjectMapper objectMapper,
            AlertEngineProperties alertEngineProperties,
            SyntheticMonitorProperties syntheticMonitorProperties,
            ApiEventRetentionProperties retentionProperties,
            ApiEventRollupProperties rollupProperties,
            SyntheticMonitorService syntheticMonitorService
    ) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.alertEngineProperties = alertEngineProperties;
        this.syntheticMonitorProperties = syntheticMonitorProperties;
        this.retentionProperties = retentionProperties;
        this.rollupProperties = rollupProperties;
        this.syntheticMonitorService = syntheticMonitorService;
    }

    @PostConstruct
    public void loadSettings() {
        loadSetting(KEY_ALERT_ENGINE, AlertEngineSettings.class, this::applyAlertEngineSettings);
        loadSetting(KEY_SYNTHETIC_MONITOR, SyntheticMonitorStoredSettings.class, this::applySyntheticMonitorStoredSettings);
        loadSetting(KEY_API_EVENT_RETENTION, ApiEventRetentionSettings.class, this::applyRetentionSettings);
        loadSetting(KEY_API_EVENT_ROLLUP, ApiEventRollupSettings.class, this::applyRollupSettings);
        loadSetting(KEY_CUSTOM_CSS, CustomCssSettings.class, settings -> {
            if (settings != null) {
                customCss = normalizeCustomCss(settings.css());
            }
        });
    }

    public SettingsSnapshot getSnapshot() {
        return new SettingsSnapshot(
                currentAlertEngineSettings(),
                currentSyntheticMonitorSettings(),
                currentRetentionSettings(),
                currentRollupSettings(),
                customCss
        );
    }

    @Transactional
    public SettingsSnapshot updateAlertEngineSettings(AlertEngineSettingsRequest request) {
        if (request == null) {
            return getSnapshot();
        }
        AlertEngineSettings current = currentAlertEngineSettings();
        AlertEngineSettings updated = new AlertEngineSettings(
                request.fixedDelayMs() != null ? request.fixedDelayMs() : current.fixedDelayMs(),
                request.currentWindowSeconds() != null ? request.currentWindowSeconds() : current.currentWindowSeconds(),
                request.baselineWindowSeconds() != null ? request.baselineWindowSeconds() : current.baselineWindowSeconds(),
                request.noTrafficWindowSeconds() != null ? request.noTrafficWindowSeconds() : current.noTrafficWindowSeconds()
        );
        applyAlertEngineSettings(updated);
        saveSetting(KEY_ALERT_ENGINE, updated);
        return getSnapshot();
    }

    @Transactional
    public SettingsSnapshot updateSyntheticMonitorSettings(SyntheticMonitorSettingsRequest request) {
        if (request == null) {
            return getSnapshot();
        }
        SyntheticMonitorStoredSettings currentStored = currentSyntheticMonitorStoredSettings();

        String nextAuthPreset = request.authPreset() != null ? request.authPreset() : currentStored.authPreset();
        String nextApiKeyHeaderName = request.apiKeyHeaderName() != null ? request.apiKeyHeaderName() : currentStored.apiKeyHeaderName();

        String nextApiKeyValue = pickSecretUpdate(request.apiKeyValue(), currentStored.apiKeyValue());
        String nextBearerToken = pickSecretUpdate(request.bearerToken(), currentStored.bearerToken());
        String nextBasicUsername = request.basicUsername() != null ? request.basicUsername() : currentStored.basicUsername();
        String nextBasicPassword = pickSecretUpdate(request.basicPassword(), currentStored.basicPassword());

        SyntheticMonitorStoredSettings updated = new SyntheticMonitorStoredSettings(
                request.enabled() != null ? request.enabled() : currentStored.enabled(),
                request.fixedDelayMs() != null ? request.fixedDelayMs() : currentStored.fixedDelayMs(),
                request.timeoutMs() != null ? request.timeoutMs() : currentStored.timeoutMs(),
                request.allowedMethods() != null ? new ArrayList<>(request.allowedMethods()) : currentStored.allowedMethods(),
                request.bodyMethods() != null ? new ArrayList<>(request.bodyMethods()) : currentStored.bodyMethods(),
                request.defaultHeaders() != null ? new LinkedHashMap<>(request.defaultHeaders()) : currentStored.defaultHeaders(),
                request.defaultBody() != null ? request.defaultBody() : currentStored.defaultBody(),
                request.skipParameterizedRoutes() != null ? request.skipParameterizedRoutes() : currentStored.skipParameterizedRoutes(),
                request.maxConcurrency() != null ? request.maxConcurrency() : currentStored.maxConcurrency(),
                request.minIntervalMs() != null ? request.minIntervalMs() : currentStored.minIntervalMs(),
                request.parameterSampleValue() != null ? request.parameterSampleValue() : currentStored.parameterSampleValue(),
                request.maxFailuresToReturn() != null ? request.maxFailuresToReturn() : currentStored.maxFailuresToReturn(),
                request.maxErrorMessageLength() != null ? request.maxErrorMessageLength() : currentStored.maxErrorMessageLength(),
                request.userAgent() != null ? request.userAgent() : currentStored.userAgent(),
                nextAuthPreset,
                nextApiKeyHeaderName,
                nextApiKeyValue,
                nextBearerToken,
                nextBasicUsername,
                nextBasicPassword,
                request.authExpiresAt() != null ? request.authExpiresAt() : currentStored.authExpiresAt(),
                request.rotationDays() != null ? request.rotationDays() : currentStored.rotationDays()
        );

        applySyntheticMonitorStoredSettings(updated);
        saveSetting(KEY_SYNTHETIC_MONITOR, updated);
        return getSnapshot();
    }

    @Transactional
    public SettingsSnapshot updateRetentionSettings(ApiEventRetentionSettingsRequest request) {
        if (request == null) {
            return getSnapshot();
        }
        ApiEventRetentionSettings current = currentRetentionSettings();
        ApiEventRetentionSettings updated = new ApiEventRetentionSettings(
                request.enabled() != null ? request.enabled() : current.enabled(),
                request.keepDays() != null ? request.keepDays() : current.keepDays(),
                request.fixedDelayMs() != null ? request.fixedDelayMs() : current.fixedDelayMs(),
                request.batchSize() != null ? request.batchSize() : current.batchSize(),
                request.maxDeletePerRun() != null ? request.maxDeletePerRun() : current.maxDeletePerRun(),
                request.dryRun() != null ? request.dryRun() : current.dryRun()
        );
        applyRetentionSettings(updated);
        saveSetting(KEY_API_EVENT_RETENTION, updated);
        return getSnapshot();
    }

    @Transactional
    public SettingsSnapshot updateRollupSettings(ApiEventRollupSettingsRequest request) {
        if (request == null) {
            return getSnapshot();
        }
        ApiEventRollupSettings current = currentRollupSettings();
        ApiEventRollupSettings updated = new ApiEventRollupSettings(
                request.enabled() != null ? request.enabled() : current.enabled(),
                request.fixedDelayMs() != null ? request.fixedDelayMs() : current.fixedDelayMs(),
                request.keepDays() != null ? request.keepDays() : current.keepDays(),
                request.maxBucketsPerRun() != null ? request.maxBucketsPerRun() : current.maxBucketsPerRun()
        );
        applyRollupSettings(updated);
        saveSetting(KEY_API_EVENT_ROLLUP, updated);
        return getSnapshot();
    }

    @Transactional
    public SettingsSnapshot updateCustomCss(CustomCssRequest request) {
        String css = request == null ? "" : normalizeCustomCss(request.css());
        customCss = css;
        saveSetting(KEY_CUSTOM_CSS, new CustomCssSettings(css));
        return getSnapshot();
    }

    private AlertEngineSettings currentAlertEngineSettings() {
        return new AlertEngineSettings(
                alertEngineProperties.getFixedDelayMs(),
                alertEngineProperties.getCurrentWindowSeconds(),
                alertEngineProperties.getBaselineWindowSeconds(),
                alertEngineProperties.getNoTrafficWindowSeconds()
        );
    }

    private SyntheticMonitorSettings currentSyntheticMonitorSettings() {
        AuthRotationStatus rotation = computeAuthRotationStatus(
                syntheticMonitorProperties.getAuthExpiresAt(),
                syntheticMonitorProperties.getRotationDays()
        );
        return new SyntheticMonitorSettings(
                syntheticMonitorProperties.isEnabled(),
                syntheticMonitorProperties.getFixedDelayMs(),
                syntheticMonitorProperties.getTimeoutMs(),
                new ArrayList<>(syntheticMonitorProperties.getAllowedMethods()),
                new ArrayList<>(syntheticMonitorProperties.getBodyMethods()),
                new LinkedHashMap<>(syntheticMonitorProperties.getDefaultHeaders()),
                syntheticMonitorProperties.getDefaultBody(),
                syntheticMonitorProperties.isSkipParameterizedRoutes(),
                syntheticMonitorProperties.getMaxConcurrency(),
                syntheticMonitorProperties.getMinIntervalMs(),
                syntheticMonitorProperties.getParameterSampleValue(),
                syntheticMonitorProperties.getMaxFailuresToReturn(),
                syntheticMonitorProperties.getMaxErrorMessageLength(),
                syntheticMonitorProperties.getUserAgent(),
                normalizeAuthPreset(syntheticMonitorProperties.getAuthPreset()),
                syntheticMonitorProperties.getApiKeyHeaderName(),
                maskSecret(syntheticMonitorProperties.getApiKeyValue()),
                maskSecret(syntheticMonitorProperties.getBearerToken()),
                syntheticMonitorProperties.getBasicUsername(),
                maskSecret(syntheticMonitorProperties.getBasicPassword()),
                syntheticMonitorProperties.getAuthExpiresAt(),
                syntheticMonitorProperties.getRotationDays(),
                rotation.status(),
                rotation.daysRemaining()
        );
    }

    private ApiEventRetentionSettings currentRetentionSettings() {
        return new ApiEventRetentionSettings(
                retentionProperties.isEnabled(),
                retentionProperties.getKeepDays(),
                retentionProperties.getFixedDelayMs(),
                retentionProperties.getBatchSize(),
                retentionProperties.getMaxDeletePerRun(),
                retentionProperties.isDryRun()
        );
    }

    private ApiEventRollupSettings currentRollupSettings() {
        return new ApiEventRollupSettings(
                rollupProperties.isEnabled(),
                rollupProperties.getFixedDelayMs(),
                rollupProperties.getKeepDays(),
                rollupProperties.getMaxBucketsPerRun()
        );
    }

    private void applyAlertEngineSettings(AlertEngineSettings settings) {
        if (settings == null) {
            return;
        }
        alertEngineProperties.setFixedDelayMs(settings.fixedDelayMs());
        alertEngineProperties.setCurrentWindowSeconds(settings.currentWindowSeconds());
        alertEngineProperties.setBaselineWindowSeconds(settings.baselineWindowSeconds());
        alertEngineProperties.setNoTrafficWindowSeconds(settings.noTrafficWindowSeconds());
    }

    private void applySyntheticMonitorStoredSettings(SyntheticMonitorStoredSettings settings) {
        if (settings == null) {
            return;
        }
        syntheticMonitorProperties.setEnabled(settings.enabled());
        syntheticMonitorProperties.setFixedDelayMs(settings.fixedDelayMs());
        syntheticMonitorProperties.setTimeoutMs(settings.timeoutMs());
        syntheticMonitorProperties.setAllowedMethods(settings.allowedMethods());
        syntheticMonitorProperties.setBodyMethods(settings.bodyMethods());
        syntheticMonitorProperties.setDefaultHeaders(settings.defaultHeaders());
        syntheticMonitorProperties.setDefaultBody(settings.defaultBody());
        syntheticMonitorProperties.setSkipParameterizedRoutes(settings.skipParameterizedRoutes());
        syntheticMonitorProperties.setMaxConcurrency(settings.maxConcurrency());
        syntheticMonitorProperties.setMinIntervalMs(settings.minIntervalMs());
        syntheticMonitorProperties.setParameterSampleValue(settings.parameterSampleValue());
        syntheticMonitorProperties.setMaxFailuresToReturn(settings.maxFailuresToReturn());
        syntheticMonitorProperties.setMaxErrorMessageLength(settings.maxErrorMessageLength());
        syntheticMonitorProperties.setUserAgent(settings.userAgent());
        syntheticMonitorProperties.setAuthPreset(settings.authPreset());
        syntheticMonitorProperties.setApiKeyHeaderName(settings.apiKeyHeaderName());
        syntheticMonitorProperties.setApiKeyValue(settings.apiKeyValue());
        syntheticMonitorProperties.setBearerToken(settings.bearerToken());
        syntheticMonitorProperties.setBasicUsername(settings.basicUsername());
        syntheticMonitorProperties.setBasicPassword(settings.basicPassword());
        syntheticMonitorProperties.setAuthExpiresAt(settings.authExpiresAt());
        syntheticMonitorProperties.setRotationDays(settings.rotationDays());
        syntheticMonitorService.refreshHttpClient();
    }

    private SyntheticMonitorStoredSettings currentSyntheticMonitorStoredSettings() {
        return new SyntheticMonitorStoredSettings(
                syntheticMonitorProperties.isEnabled(),
                syntheticMonitorProperties.getFixedDelayMs(),
                syntheticMonitorProperties.getTimeoutMs(),
                new ArrayList<>(syntheticMonitorProperties.getAllowedMethods()),
                new ArrayList<>(syntheticMonitorProperties.getBodyMethods()),
                new LinkedHashMap<>(syntheticMonitorProperties.getDefaultHeaders()),
                syntheticMonitorProperties.getDefaultBody(),
                syntheticMonitorProperties.isSkipParameterizedRoutes(),
                syntheticMonitorProperties.getMaxConcurrency(),
                syntheticMonitorProperties.getMinIntervalMs(),
                syntheticMonitorProperties.getParameterSampleValue(),
                syntheticMonitorProperties.getMaxFailuresToReturn(),
                syntheticMonitorProperties.getMaxErrorMessageLength(),
                syntheticMonitorProperties.getUserAgent(),
                normalizeAuthPreset(syntheticMonitorProperties.getAuthPreset()),
                syntheticMonitorProperties.getApiKeyHeaderName(),
                syntheticMonitorProperties.getApiKeyValue(),
                syntheticMonitorProperties.getBearerToken(),
                syntheticMonitorProperties.getBasicUsername(),
                syntheticMonitorProperties.getBasicPassword(),
                syntheticMonitorProperties.getAuthExpiresAt(),
                syntheticMonitorProperties.getRotationDays()
        );
    }

    private record AuthRotationStatus(String status, Long daysRemaining) {
    }

    private static AuthRotationStatus computeAuthRotationStatus(String expiresAt, Integer rotationDays) {
        if ((expiresAt == null || expiresAt.isBlank()) && (rotationDays == null || rotationDays <= 0)) {
            return new AuthRotationStatus("UNKNOWN", null);
        }

        Instant now = Instant.now();
        Instant expiry = null;
        if (expiresAt != null && !expiresAt.isBlank()) {
            try {
                expiry = Instant.parse(expiresAt.trim());
            } catch (Exception ignored) {
                expiry = null;
            }
        }

        if (expiry == null) {
            return new AuthRotationStatus("UNKNOWN", null);
        }

        long daysRemaining = ChronoUnit.DAYS.between(now, expiry);
        if (daysRemaining < 0) {
            return new AuthRotationStatus("EXPIRED", daysRemaining);
        }

        int threshold = 3;
        if (rotationDays != null && rotationDays > 0) {
            threshold = Math.max(1, Math.min(7, rotationDays / 4));
        }

        if (daysRemaining <= threshold) {
            return new AuthRotationStatus("EXPIRING", daysRemaining);
        }
        return new AuthRotationStatus("VALID", daysRemaining);
    }

    private static String normalizeAuthPreset(String preset) {
        if (preset == null || preset.isBlank()) {
            return "NONE";
        }
        String upper = preset.trim().toUpperCase();
        return switch (upper) {
            case "API_KEY", "BEARER", "BASIC", "NONE" -> upper;
            default -> "NONE";
        };
    }

    private static String pickSecretUpdate(String maybeNew, String current) {
        if (maybeNew == null) {
            return current;
        }
        if (maybeNew.isBlank()) {
            return current;
        }
        return maybeNew;
    }

    private static String maskSecret(String secret) {
        if (secret == null || secret.isBlank()) {
            return null;
        }
        String trimmed = secret.trim();
        if (trimmed.length() <= 4) {
            return "***";
        }
        return "***" + trimmed.substring(trimmed.length() - 4);
    }

    private void applyRetentionSettings(ApiEventRetentionSettings settings) {
        if (settings == null) {
            return;
        }
        retentionProperties.setEnabled(settings.enabled());
        retentionProperties.setKeepDays(settings.keepDays());
        retentionProperties.setFixedDelayMs(settings.fixedDelayMs());
        retentionProperties.setBatchSize(settings.batchSize());
        retentionProperties.setMaxDeletePerRun(settings.maxDeletePerRun());
        retentionProperties.setDryRun(settings.dryRun());
    }

    private void applyRollupSettings(ApiEventRollupSettings settings) {
        if (settings == null) {
            return;
        }
        rollupProperties.setEnabled(settings.enabled());
        rollupProperties.setFixedDelayMs(settings.fixedDelayMs());
        rollupProperties.setKeepDays(settings.keepDays());
        rollupProperties.setMaxBucketsPerRun(settings.maxBucketsPerRun());
    }

    private <T> void loadSetting(String key, Class<T> type, Consumer<T> consumer) {
        repository.findById(key).ifPresent(entity -> {
            String json = entity.getValueJson();
            if (json == null || json.isBlank()) {
                return;
            }
            try {
                T value = objectMapper.readValue(json, type);
                consumer.accept(value);
            } catch (Exception e) {
                log.warn("Failed to load settings {}", key, e);
            }
        });
    }

    private <T> void saveSetting(String key, T value) {
        try {
            String json = objectMapper.writeValueAsString(value);
            SettingsEntity entity = repository.findById(key).orElseGet(() -> {
                SettingsEntity created = new SettingsEntity();
                created.setConfigKey(key);
                return created;
            });
            entity.setValueJson(json);
            repository.save(entity);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to persist settings: " + key, e);
        }
    }

    private static String normalizeCustomCss(String css) {
        return css == null ? "" : css;
    }
}
