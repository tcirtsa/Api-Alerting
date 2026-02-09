package com.graduation.apialerting.alert;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Validated
@Component
@ConfigurationProperties(prefix = "alert.engine")
public class AlertEngineProperties {

    @Min(1000)
    private long fixedDelayMs = 60_000;

    @Min(10)
    private int currentWindowSeconds = 300;

    @Min(10)
    private int baselineWindowSeconds = 3_600;

    @Min(10)
    private int noTrafficWindowSeconds = 600;

    public long getFixedDelayMs() {
        return fixedDelayMs;
    }

    public void setFixedDelayMs(long fixedDelayMs) {
        this.fixedDelayMs = fixedDelayMs;
    }

    public int getCurrentWindowSeconds() {
        return currentWindowSeconds;
    }

    public void setCurrentWindowSeconds(int currentWindowSeconds) {
        this.currentWindowSeconds = currentWindowSeconds;
    }

    public int getBaselineWindowSeconds() {
        return baselineWindowSeconds;
    }

    public void setBaselineWindowSeconds(int baselineWindowSeconds) {
        this.baselineWindowSeconds = baselineWindowSeconds;
    }

    public int getNoTrafficWindowSeconds() {
        return noTrafficWindowSeconds;
    }

    public void setNoTrafficWindowSeconds(int noTrafficWindowSeconds) {
        this.noTrafficWindowSeconds = noTrafficWindowSeconds;
    }
}
