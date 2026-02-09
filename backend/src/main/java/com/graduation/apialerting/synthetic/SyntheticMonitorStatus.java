package com.graduation.apialerting.synthetic;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(description = "合成探测运行状态")
public record SyntheticMonitorStatus(
        @Schema(description = "当前服务器时间") Instant now,
        @Schema(description = "是否启用", example = "true") boolean enabled,
        @Schema(description = "执行间隔（毫秒）", example = "60000") long fixedDelayMs,
        @Schema(description = "请求超时（毫秒）", example = "5000") long timeoutMs,
        @Schema(description = "允许方法", example = "[\"GET\",\"HEAD\"]") List<String> allowedMethods,
        @Schema(description = "允许请求体方法", example = "[\"POST\",\"PUT\"]") List<String> bodyMethods,
        @Schema(description = "是否跳过参数化路由", example = "true") boolean skipParameterizedRoutes,
        @Schema(description = "最大并发", example = "4") int maxConcurrency,
        @Schema(description = "最小间隔（毫秒）", example = "0") long minIntervalMs,
        @Schema(description = "参数采样值", example = "1") String parameterSampleValue,
        @Schema(description = "最大失败返回数", example = "200") int maxFailuresToReturn,
        @Schema(description = "错误信息最大长度", example = "512") int maxErrorMessageLength,
        @Schema(description = "User-Agent", example = "api-alerting-synthetic-monitor") String userAgent
) {
}
