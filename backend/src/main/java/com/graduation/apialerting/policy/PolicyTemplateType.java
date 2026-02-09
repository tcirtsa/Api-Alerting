package com.graduation.apialerting.policy;

public enum PolicyTemplateType {
    ERROR_RATE_SPIKE(
            "错误率突增",
            1.0,
            50,
            300,
            "检测 5xx 错误率相对基线突增。",
            "当前窗口 5xx 错误率 > 基线窗口 5xx 错误率 × multiplier（且当前窗口 5xx>0）。",
            "误报多：提高 minSampleCount 或 multiplier；漏报：降低 multiplier 或 minSampleCount。"
    ),
    LATENCY_REGRESSION(
            "延迟回归",
            1.5,
            50,
            300,
            "检测平均延迟相对基线回归（变慢）。",
            "当前窗口 avgLatencyMs > 基线窗口 avgLatencyMs × multiplier。",
            "误报多：提高 minSampleCount 或 multiplier；漏报：降低 multiplier 或 minSampleCount。"
    ),
    NO_TRAFFIC(
            "无流量/断流",
            1.0,
            1,
            300,
            "检测接口在一段时间内完全没有请求（断流）。",
            "基线窗口有足够样本（baselineTotal >= minSampleCount），且 noTrafficWindow 内 currentTotal == 0。",
            "如果频繁误报：提高 minSampleCount（要求基线更稳定）；如果想更敏感：降低 noTrafficWindowSeconds（配置项）。"
    ),
    TRAFFIC_SPIKE(
            "异常流量突增",
            2.0,
            50,
            300,
            "检测流量（RPS）相对基线异常升高。",
            "当前窗口 RPS > 基线窗口 RPS × multiplier。",
            "误报多：提高 minSampleCount 或 multiplier；漏报：降低 multiplier。"
    ),
    TRAFFIC_DROP(
            "异常流量骤降",
            0.5,
            50,
            300,
            "检测流量（RPS）相对基线异常下降（但不为 0，避免与断流重复）。",
            "currentTotal != 0 且 当前窗口 RPS < 基线窗口 RPS × multiplier。",
            "误报多：降低 multiplier（更接近 1）或提高 minSampleCount；漏报：提高敏感度可提高 multiplier（更接近 0）。"
    ),
    CLIENT_ERROR_RATE_SPIKE(
            "4xx 错误率突增",
            2.0,
            50,
            300,
            "检测 4xx 错误率相对基线突增（通常是客户端请求异常或参数问题）。",
            "当前窗口 4xx 错误率 > 基线窗口 4xx 错误率 × multiplier（且当前窗口 4xx>0）。",
            "误报多：提高 minSampleCount 或 multiplier；漏报：降低 multiplier 或 minSampleCount。"
    ),
    RATE_LIMIT_SPIKE(
            "429 限流突增",
            1.0,
            20,
            300,
            "检测 429（限流）比例相对基线突增。",
            "当前窗口 429 比例 > 基线窗口 429 比例 × multiplier（且当前窗口 429>0）。",
            "误报多：提高 minSampleCount 或 multiplier；漏报：降低 multiplier。"
    );

    private final String displayName;
    private final double defaultMultiplier;
    private final int defaultMinSampleCount;
    private final int defaultCooldownSeconds;

    private final String description;
    private final String triggerCondition;
    private final String tuningTips;

    PolicyTemplateType(
            String displayName,
            double defaultMultiplier,
            int defaultMinSampleCount,
            int defaultCooldownSeconds,
            String description,
            String triggerCondition,
            String tuningTips
    ) {
        this.displayName = displayName;
        this.defaultMultiplier = defaultMultiplier;
        this.defaultMinSampleCount = defaultMinSampleCount;
        this.defaultCooldownSeconds = defaultCooldownSeconds;
        this.description = description;
        this.triggerCondition = triggerCondition;
        this.tuningTips = tuningTips;
    }

    public String getDisplayName() {
        return displayName;
    }

    public double getDefaultMultiplier() {
        return defaultMultiplier;
    }

    public int getDefaultMinSampleCount() {
        return defaultMinSampleCount;
    }

    public int getDefaultCooldownSeconds() {
        return defaultCooldownSeconds;
    }

    public String getDescription() {
        return description;
    }

    public String getTriggerCondition() {
        return triggerCondition;
    }

    public String getTuningTips() {
        return tuningTips;
    }
}
