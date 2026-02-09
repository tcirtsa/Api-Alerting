package com.graduation.apialerting.synthetic;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Validated
@Component
@ConfigurationProperties(prefix = "synthetic.monitor")
public class SyntheticMonitorProperties {

    private boolean enabled = true;

    @Min(1000)
    private long fixedDelayMs = 60_000;

    @Min(100)
    private long timeoutMs = 5_000;

    private List<String> allowedMethods = new ArrayList<>(List.of("GET", "HEAD"));

    private List<String> bodyMethods = new ArrayList<>(List.of("POST", "PUT", "PATCH"));

    private Map<String, String> defaultHeaders = new LinkedHashMap<>();

    private String defaultBody;

    private boolean skipParameterizedRoutes = true;

    @Min(1)
    private int maxConcurrency = 4;

    @Min(0)
    private long minIntervalMs = 0;

    private String parameterSampleValue = "1";

    @Min(1)
    private int maxFailuresToReturn = 200;

    @Min(1)
    private int maxErrorMessageLength = 512;

    private String userAgent = "api-alerting-synthetic-monitor";

    private String authPreset = "NONE";

    private String apiKeyHeaderName = "X-API-Key";

    private String apiKeyValue;

    private String bearerToken;

    private String basicUsername;

    private String basicPassword;

    private String authExpiresAt;

    private Integer rotationDays;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public long getFixedDelayMs() {
        return fixedDelayMs;
    }

    public void setFixedDelayMs(long fixedDelayMs) {
        this.fixedDelayMs = fixedDelayMs;
    }

    public long getTimeoutMs() {
        return timeoutMs;
    }

    public void setTimeoutMs(long timeoutMs) {
        this.timeoutMs = timeoutMs;
    }

    public List<String> getAllowedMethods() {
        return allowedMethods;
    }

    public void setAllowedMethods(List<String> allowedMethods) {
        this.allowedMethods = allowedMethods == null ? new ArrayList<>() : new ArrayList<>(allowedMethods);
    }

    public List<String> getBodyMethods() {
        return bodyMethods;
    }

    public void setBodyMethods(List<String> bodyMethods) {
        this.bodyMethods = bodyMethods == null ? new ArrayList<>() : new ArrayList<>(bodyMethods);
    }

    public Map<String, String> getDefaultHeaders() {
        return defaultHeaders;
    }

    public void setDefaultHeaders(Map<String, String> defaultHeaders) {
        this.defaultHeaders = defaultHeaders == null ? new LinkedHashMap<>() : new LinkedHashMap<>(defaultHeaders);
    }

    public String getDefaultBody() {
        return defaultBody;
    }

    public void setDefaultBody(String defaultBody) {
        this.defaultBody = defaultBody;
    }

    public boolean isSkipParameterizedRoutes() {
        return skipParameterizedRoutes;
    }

    public void setSkipParameterizedRoutes(boolean skipParameterizedRoutes) {
        this.skipParameterizedRoutes = skipParameterizedRoutes;
    }

    public int getMaxConcurrency() {
        return maxConcurrency;
    }

    public void setMaxConcurrency(int maxConcurrency) {
        this.maxConcurrency = maxConcurrency;
    }

    public long getMinIntervalMs() {
        return minIntervalMs;
    }

    public void setMinIntervalMs(long minIntervalMs) {
        this.minIntervalMs = minIntervalMs;
    }

    public String getParameterSampleValue() {
        return parameterSampleValue;
    }

    public void setParameterSampleValue(String parameterSampleValue) {
        this.parameterSampleValue = parameterSampleValue;
    }

    public int getMaxFailuresToReturn() {
        return maxFailuresToReturn;
    }

    public void setMaxFailuresToReturn(int maxFailuresToReturn) {
        this.maxFailuresToReturn = maxFailuresToReturn;
    }

    public int getMaxErrorMessageLength() {
        return maxErrorMessageLength;
    }

    public void setMaxErrorMessageLength(int maxErrorMessageLength) {
        this.maxErrorMessageLength = maxErrorMessageLength;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    public String getAuthPreset() {
        return authPreset;
    }

    public void setAuthPreset(String authPreset) {
        this.authPreset = authPreset;
    }

    public String getApiKeyHeaderName() {
        return apiKeyHeaderName;
    }

    public void setApiKeyHeaderName(String apiKeyHeaderName) {
        this.apiKeyHeaderName = apiKeyHeaderName;
    }

    public String getApiKeyValue() {
        return apiKeyValue;
    }

    public void setApiKeyValue(String apiKeyValue) {
        this.apiKeyValue = apiKeyValue;
    }

    public String getBearerToken() {
        return bearerToken;
    }

    public void setBearerToken(String bearerToken) {
        this.bearerToken = bearerToken;
    }

    public String getBasicUsername() {
        return basicUsername;
    }

    public void setBasicUsername(String basicUsername) {
        this.basicUsername = basicUsername;
    }

    public String getBasicPassword() {
        return basicPassword;
    }

    public void setBasicPassword(String basicPassword) {
        this.basicPassword = basicPassword;
    }

    public String getAuthExpiresAt() {
        return authExpiresAt;
    }

    public void setAuthExpiresAt(String authExpiresAt) {
        this.authExpiresAt = authExpiresAt;
    }

    public Integer getRotationDays() {
        return rotationDays;
    }

    public void setRotationDays(Integer rotationDays) {
        this.rotationDays = rotationDays;
    }
}
