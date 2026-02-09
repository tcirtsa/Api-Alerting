package com.graduation.apialerting.settings;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;

import java.util.List;
import java.util.Map;

public final class SettingsModels {

    private SettingsModels() {
    }

    @Schema(description = "设置快照：用于一次性返回系统全部运行参数")
    public record SettingsSnapshot(
            @Schema(description = "告警引擎设置") AlertEngineSettings alertEngine,
            @Schema(description = "合成探测设置") SyntheticMonitorSettings syntheticMonitor,
            @Schema(description = "api_event Retention 设置") ApiEventRetentionSettings apiEventRetention,
            @Schema(description = "api_event Rollup 设置") ApiEventRollupSettings apiEventRollup,
            @Schema(description = "自定义 CSS（可为空）", example = ".topbar { background: #0f172a; }") String customCss
    ) {
    }

    @Schema(description = "告警引擎运行参数")
    public record AlertEngineSettings(
            @Schema(description = "评估调度间隔（毫秒）", example = "60000") long fixedDelayMs,
            @Schema(description = "当前窗口（秒）", example = "300") int currentWindowSeconds,
            @Schema(description = "基线窗口（秒）", example = "3600") int baselineWindowSeconds,
            @Schema(description = "无流量窗口（秒）", example = "600") int noTrafficWindowSeconds
    ) {
    }

    @Schema(description = "合成探测（Synthetic Monitoring）全局设置")
    public record SyntheticMonitorSettings(
            @Schema(description = "是否启用合成探测定时任务", example = "true") boolean enabled,
            @Schema(description = "执行间隔（毫秒）", example = "60000") long fixedDelayMs,
            @Schema(description = "请求超时（毫秒）", example = "5000") long timeoutMs,
            @Schema(description = "允许探测的 HTTP 方法", example = "[\"GET\",\"HEAD\"]") List<String> allowedMethods,
            @Schema(description = "允许携带请求体的 HTTP 方法", example = "[\"POST\",\"PUT\"]") List<String> bodyMethods,
            @Schema(description = "默认 Headers", example = "{\"User-Agent\":\"api-alerting\"}") Map<String, String> defaultHeaders,
            @Schema(description = "默认 Body（可为空）", example = "") String defaultBody,
            @Schema(description = "是否默认跳过带参数路由（/users/{id}）", example = "true") boolean skipParameterizedRoutes,
            @Schema(description = "最大并发数", example = "4") int maxConcurrency,
            @Schema(description = "最小间隔（毫秒）：用于全局限速", example = "0") long minIntervalMs,
            @Schema(description = "参数路由采样值（用于 {id} 这种参数）", example = "1") String parameterSampleValue,
            @Schema(description = "最大失败返回数：避免 payload 过大", example = "200") int maxFailuresToReturn,
            @Schema(description = "错误信息最大长度", example = "512") int maxErrorMessageLength,
            @Schema(description = "User-Agent", example = "api-alerting-synthetic-monitor") String userAgent,

            @Schema(description = "鉴权预设：NONE/API_KEY/BEARER/BASIC", example = "NONE") String authPreset,
            @Schema(description = "API Key Header 名（仅 authPreset=API_KEY 生效）", example = "X-API-Key") String apiKeyHeaderName,
            @Schema(description = "API Key（脱敏展示，仅用于回显）", example = "***abcd") String apiKeyMasked,
            @Schema(description = "Bearer Token（脱敏展示，仅用于回显）", example = "***wxyz") String bearerTokenMasked,
            @Schema(description = "Basic 用户名（可为空）", example = "robot") String basicUsername,
            @Schema(description = "Basic 密码（脱敏展示，仅用于回显）", example = "***") String basicPasswordMasked,
            @Schema(description = "鉴权凭证过期时间（ISO-8601，可为空）", example = "2026-03-01T00:00:00Z") String authExpiresAt,
            @Schema(description = "轮换周期（天，可为空）：用于到期提醒", example = "30") Integer rotationDays,
            @Schema(description = "鉴权凭证状态：UNKNOWN/VALID/EXPIRING/EXPIRED", example = "UNKNOWN") String authStatus,
            @Schema(description = "距离过期剩余天数（可为空）", example = "12") Long authDaysRemaining
    ) {
    }

    @Schema(description = "合成探测（Synthetic Monitoring）持久化设置：包含鉴权密钥等敏感字段（仅用于服务端保存/加载，不建议直接回显给前端）")
    public record SyntheticMonitorStoredSettings(
            @Schema(description = "是否启用合成探测定时任务", example = "true") boolean enabled,
            @Schema(description = "执行间隔（毫秒）", example = "60000") long fixedDelayMs,
            @Schema(description = "请求超时（毫秒）", example = "5000") long timeoutMs,
            @Schema(description = "允许探测的 HTTP 方法", example = "[\"GET\",\"HEAD\"]") List<String> allowedMethods,
            @Schema(description = "允许携带请求体的 HTTP 方法", example = "[\"POST\",\"PUT\"]") List<String> bodyMethods,
            @Schema(description = "默认 Headers", example = "{\"User-Agent\":\"api-alerting\"}") Map<String, String> defaultHeaders,
            @Schema(description = "默认 Body（可为空）", example = "") String defaultBody,
            @Schema(description = "是否默认跳过带参数路由（/users/{id}）", example = "true") boolean skipParameterizedRoutes,
            @Schema(description = "最大并发数", example = "4") int maxConcurrency,
            @Schema(description = "最小间隔（毫秒）：用于全局限速", example = "0") long minIntervalMs,
            @Schema(description = "参数路由采样值（用于 {id} 这种参数）", example = "1") String parameterSampleValue,
            @Schema(description = "最大失败返回数：避免 payload 过大", example = "200") int maxFailuresToReturn,
            @Schema(description = "错误信息最大长度", example = "512") int maxErrorMessageLength,
            @Schema(description = "User-Agent", example = "api-alerting-synthetic-monitor") String userAgent,

            @Schema(description = "鉴权预设：NONE/API_KEY/BEARER/BASIC", example = "NONE") String authPreset,
            @Schema(description = "API Key Header 名（仅 authPreset=API_KEY 生效）", example = "X-API-Key") String apiKeyHeaderName,
            @Schema(description = "API Key（敏感字段）") String apiKeyValue,
            @Schema(description = "Bearer Token（敏感字段）") String bearerToken,
            @Schema(description = "Basic 用户名（可为空）", example = "robot") String basicUsername,
            @Schema(description = "Basic 密码（敏感字段）") String basicPassword,
            @Schema(description = "鉴权凭证过期时间（ISO-8601，可为空）", example = "2026-03-01T00:00:00Z") String authExpiresAt,
            @Schema(description = "轮换周期（天，可为空）：用于到期提醒", example = "30") Integer rotationDays
    ) {
    }

    @Schema(description = "api_event 数据保留（Retention）设置")
    public record ApiEventRetentionSettings(
            @Schema(description = "是否启用 retention 定时任务", example = "true") boolean enabled,
            @Schema(description = "保留天数", example = "7") int keepDays,
            @Schema(description = "执行间隔（毫秒）", example = "3600000") long fixedDelayMs,
            @Schema(description = "批次大小", example = "1000") int batchSize,
            @Schema(description = "单次最大删除量", example = "20000") int maxDeletePerRun,
            @Schema(description = "默认是否演练（不实际删除）", example = "false") boolean dryRun
    ) {
    }

    @Schema(description = "api_event Rollup（分钟/小时桶聚合）设置")
    public record ApiEventRollupSettings(
            @Schema(description = "是否启用 rollup 定时任务", example = "true") boolean enabled,
            @Schema(description = "执行间隔（毫秒）", example = "60000") long fixedDelayMs,
            @Schema(description = "保留天数", example = "30") int keepDays,
            @Schema(description = "单次最大桶数", example = "120") int maxBucketsPerRun
    ) {
    }

    @Schema(description = "自定义 CSS 设置")
    public record CustomCssSettings(
            @Schema(description = "自定义 CSS 文本", example = ".topbar { background: #0f172a; }") String css
    ) {
    }

    @Schema(description = "告警引擎设置请求（部分更新：字段可为空）")
    public record AlertEngineSettingsRequest(
            @Min(1000)
            @Schema(description = "评估调度间隔（毫秒）", example = "60000")
            Long fixedDelayMs,
            @Min(10)
            @Schema(description = "当前窗口（秒）", example = "300")
            Integer currentWindowSeconds,
            @Min(10)
            @Schema(description = "基线窗口（秒）", example = "3600")
            Integer baselineWindowSeconds,
            @Min(10)
            @Schema(description = "无流量窗口（秒）", example = "600")
            Integer noTrafficWindowSeconds
    ) {
    }

    @Schema(description = "合成探测设置请求（部分更新：字段可为空）")
    public record SyntheticMonitorSettingsRequest(
            @Schema(description = "是否启用", example = "true") Boolean enabled,
            @Min(1000)
            @Schema(description = "执行间隔（毫秒）", example = "60000") Long fixedDelayMs,
            @Min(100)
            @Schema(description = "请求超时（毫秒）", example = "5000") Long timeoutMs,
            @Schema(description = "允许方法", example = "[\"GET\",\"HEAD\"]") List<String> allowedMethods,
            @Schema(description = "请求体方法", example = "[\"POST\",\"PUT\"]") List<String> bodyMethods,
            @Schema(description = "默认 Headers", example = "{\"Authorization\":\"Bearer ...\"}") Map<String, String> defaultHeaders,
            @Schema(description = "默认 Body", example = "") String defaultBody,
            @Schema(description = "是否跳过参数化路由", example = "true") Boolean skipParameterizedRoutes,
            @Min(1)
            @Schema(description = "最大并发数", example = "4") Integer maxConcurrency,
            @Min(0)
            @Schema(description = "最小间隔（毫秒）", example = "0") Long minIntervalMs,
            @Schema(description = "参数样例值", example = "1") String parameterSampleValue,
            @Min(1)
            @Schema(description = "最大失败返回数", example = "200") Integer maxFailuresToReturn,
            @Min(1)
            @Schema(description = "错误信息最大长度", example = "512") Integer maxErrorMessageLength,
            @Schema(description = "User-Agent", example = "api-alerting-synthetic-monitor") String userAgent,

            @Schema(description = "鉴权预设：NONE/API_KEY/BEARER/BASIC", example = "NONE") String authPreset,
            @Schema(description = "API Key Header 名（仅 authPreset=API_KEY 生效）", example = "X-API-Key") String apiKeyHeaderName,
            @Schema(description = "API Key（仅用于更新；留空/不传表示保持不变）", example = "your-api-key") String apiKeyValue,
            @Schema(description = "Bearer Token（仅用于更新；留空/不传表示保持不变）", example = "Bearer ...") String bearerToken,
            @Schema(description = "Basic 用户名（仅用于更新；不传表示保持不变）", example = "robot") String basicUsername,
            @Schema(description = "Basic 密码（仅用于更新；留空/不传表示保持不变）", example = "password") String basicPassword,
            @Schema(description = "鉴权凭证过期时间（ISO-8601，可为空）", example = "2026-03-01T00:00:00Z") String authExpiresAt,
            @Schema(description = "轮换周期（天，可为空）：用于到期提醒", example = "30") Integer rotationDays
    ) {
    }

    @Schema(description = "Retention 设置请求（部分更新：字段可为空）")
    public record ApiEventRetentionSettingsRequest(
            @Schema(description = "是否启用", example = "true") Boolean enabled,
            @Min(1)
            @Schema(description = "保留天数", example = "7") Integer keepDays,
            @Min(1000)
            @Schema(description = "执行间隔（毫秒）", example = "3600000") Long fixedDelayMs,
            @Min(1)
            @Schema(description = "批次大小", example = "1000") Integer batchSize,
            @Min(1)
            @Schema(description = "单次最大删除量", example = "20000") Integer maxDeletePerRun,
            @Schema(description = "是否演练", example = "false") Boolean dryRun
    ) {
    }

    @Schema(description = "Rollup 设置请求（部分更新：字段可为空）")
    public record ApiEventRollupSettingsRequest(
            @Schema(description = "是否启用", example = "true") Boolean enabled,
            @Min(1000)
            @Schema(description = "执行间隔（毫秒）", example = "60000") Long fixedDelayMs,
            @Min(1)
            @Schema(description = "保留天数", example = "30") Integer keepDays,
            @Min(1)
            @Schema(description = "单次最大桶数", example = "120") Integer maxBucketsPerRun
    ) {
    }

    @Schema(description = "自定义 CSS 更新请求")
    public record CustomCssRequest(
            @Schema(description = "CSS 文本", example = ".topbar { background: #0f172a; }") String css
    ) {
    }
}
