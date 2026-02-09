package com.graduation.apialerting.ingest;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Validated
@Component
@ConfigurationProperties(prefix = "ops.api-event-rollup")
public class ApiEventRollupProperties {

    private boolean enabled = true;

    @Min(1000)
    private long fixedDelayMs = 60_000;

    @Min(1)
    private int keepDays = 30;

    @Min(1)
    private int maxBucketsPerRun = 120;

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

    public int getKeepDays() {
        return keepDays;
    }

    public void setKeepDays(int keepDays) {
        this.keepDays = keepDays;
    }

    public int getMaxBucketsPerRun() {
        return maxBucketsPerRun;
    }

    public void setMaxBucketsPerRun(int maxBucketsPerRun) {
        this.maxBucketsPerRun = maxBucketsPerRun;
    }
}
