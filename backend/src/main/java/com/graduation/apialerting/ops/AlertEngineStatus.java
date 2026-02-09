package com.graduation.apialerting.ops;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "告警引擎运行状态")
public record AlertEngineStatus(
        @Schema(description = "当前服务器时间", example = "2026-02-08T16:00:00Z") Instant now,
        @Schema(description = "调度间隔（毫秒）", example = "60000") long fixedDelayMs,
        @Schema(description = "当前窗口（秒）", example = "300") int currentWindowSeconds,
        @Schema(description = "基线窗口（秒）", example = "3600") int baselineWindowSeconds,
        @Schema(description = "无流量窗口（秒）", example = "600") int noTrafficWindowSeconds
) {
}
