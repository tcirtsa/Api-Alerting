package com.graduation.apialerting.ops;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Validated
@Component
@ConfigurationProperties(prefix = "ops.api-event-retention")
public class ApiEventRetentionProperties {

    private boolean enabled = true;

    @Min(1)
    private int keepDays = 7;

    @Min(1000)
    private long fixedDelayMs = 3_600_000;

    @Min(1)
    private int batchSize = 1000;

    @Min(1)
    private int maxDeletePerRun = 20_000;

    private boolean dryRun = false;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getKeepDays() {
        return keepDays;
    }

    public void setKeepDays(int keepDays) {
        this.keepDays = keepDays;
    }

    public long getFixedDelayMs() {
        return fixedDelayMs;
    }

    public void setFixedDelayMs(long fixedDelayMs) {
        this.fixedDelayMs = fixedDelayMs;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public void setBatchSize(int batchSize) {
        this.batchSize = batchSize;
    }

    public int getMaxDeletePerRun() {
        return maxDeletePerRun;
    }

    public void setMaxDeletePerRun(int maxDeletePerRun) {
        this.maxDeletePerRun = maxDeletePerRun;
    }

    public boolean isDryRun() {
        return dryRun;
    }

    public void setDryRun(boolean dryRun) {
        this.dryRun = dryRun;
    }
}
