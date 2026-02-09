package com.graduation.apialerting.stats;

import com.graduation.apialerting.alert.AlertRepository;
import com.graduation.apialerting.common.ApiResponse;
import com.graduation.apialerting.ingest.ApiEventAggregationRow;
import com.graduation.apialerting.ingest.ApiEventRepository;
import com.graduation.apialerting.ingest.ApiEventRollupBucketTotals;
import com.graduation.apialerting.ingest.ApiEventRollupRepository;
import com.graduation.apialerting.ingest.ApiEventRollupTotals;
import com.graduation.apialerting.ingest.RollupBucketType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/stats")
@Tag(name = "统计", description = "统计与趋势：用于首页/告警页的数据概览与趋势图")
public class StatsController {

    private final ApiEventRepository apiEventRepository;
    private final ApiEventRollupRepository rollupRepository;
    private final AlertRepository alertRepository;

    public StatsController(
            ApiEventRepository apiEventRepository,
            ApiEventRollupRepository rollupRepository,
            AlertRepository alertRepository
    ) {
        this.apiEventRepository = apiEventRepository;
        this.rollupRepository = rollupRepository;
        this.alertRepository = alertRepository;
    }

    @GetMapping("/recent")
    @Operation(
            summary = "最近统计概览",
            description = "返回最近 1 小时/24 小时的请求量、错误量、平均延迟，以及当前活跃告警数。可按 service/environment 过滤。"
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<RecentStatsResponse> recent(
            @RequestParam(required = false)
            @Parameter(name = "serviceName", description = "服务名称（可选）", example = "user-service")
            String serviceName,
            @RequestParam(required = false)
            @Parameter(name = "environment", description = "环境名称（可选）", example = "prod")
            String environment
    ) {
        String s = normalize(serviceName);
        String env = normalize(environment);

        Instant now = Instant.now();

        WindowStats last1h = buildWindow(now.minus(Duration.ofHours(1)), now, s, env);
        WindowStats last24h = buildWindow(now.minus(Duration.ofHours(24)), now, s, env);

        long activeAlerts = alertRepository.countActiveInScope(s, env);

        return ApiResponse.ok(new RecentStatsResponse(now, activeAlerts, last1h, last24h));
    }

    @GetMapping("/trend")
    @Operation(
            summary = "趋势数据",
            description = "返回指定小时窗口内（默认 24h）的分钟/小时桶趋势数据，包含请求量与错误量、平均延迟。窗口越大自动切换为小时桶。"
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "成功"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "服务器内部错误", content = @Content)
    })
    public ApiResponse<TrendResponse> trend(
            @RequestParam(required = false)
            @Parameter(name = "serviceName", description = "服务名称（可选）", example = "user-service")
            String serviceName,
            @RequestParam(required = false)
            @Parameter(name = "environment", description = "环境名称（可选）", example = "prod")
            String environment,
            @RequestParam(defaultValue = "24")
            @Parameter(name = "hours", description = "统计窗口小时数（1~720）", example = "24")
            int hours
    ) {
        String s = normalize(serviceName);
        String env = normalize(environment);

        int clampedHours = clamp(hours, 1, 24 * 30);
        Instant now = Instant.now();
        Duration window = Duration.ofHours(clampedHours);

        RollupBucketType bucketType = resolveBucketType(window);
        Duration bucketSize = bucketType == RollupBucketType.HOUR ? Duration.ofHours(1) : Duration.ofMinutes(1);

        Instant alignedEnd = truncate(now, bucketType);
        Instant alignedStart = truncate(now.minus(window), bucketType);
        Instant fullStart = now.minus(window).equals(alignedStart) ? alignedStart : alignedStart.plus(bucketSize);
        Instant fullEnd = alignedEnd;

        if (!fullStart.isBefore(fullEnd)) {
            return ApiResponse.ok(new TrendResponse(now, fullStart, fullEnd, bucketType, bucketSize.getSeconds(), 0, 0, 0.0, List.of()));
        }

        List<ApiEventRollupBucketTotals> rows = rollupRepository.sumBucketsInWindow(bucketType, fullStart, fullEnd, s, env);
        Map<Instant, ApiEventRollupBucketTotals> byBucket = new HashMap<>();
        for (ApiEventRollupBucketTotals row : rows) {
            byBucket.put(row.bucketStart(), row);
        }

        List<TrendPoint> points = new ArrayList<>();
        Instant cursor = fullStart;
        while (cursor.isBefore(fullEnd)) {
            ApiEventRollupBucketTotals row = byBucket.get(cursor);
            long totalEvents = row == null ? 0 : row.totalEvents();
            long count5xx = row == null ? 0 : row.count5xx();
            long count4xx = row == null ? 0 : row.count4xx();
            long count429 = row == null ? 0 : row.count429();
            long sumLatencyMs = row == null ? 0 : row.sumLatencyMs();
            long latencyCount = row == null ? 0 : row.latencyCount();
            Double avgLatencyMs = latencyCount == 0 ? null : (double) sumLatencyMs / (double) latencyCount;

            points.add(new TrendPoint(cursor, totalEvents, count5xx, count4xx, count429, avgLatencyMs));
            cursor = cursor.plus(bucketSize);
        }

        long expectedBuckets = points.size();
        long actualBuckets = expectedBuckets == 0 ? 0 : rollupRepository.countDistinctBucketStarts(bucketType, fullStart, fullEnd);
        double coverageRatio = expectedBuckets == 0 ? 0.0 : (double) actualBuckets / (double) expectedBuckets;

        return ApiResponse.ok(new TrendResponse(
                now,
                fullStart,
                fullEnd,
                bucketType,
                bucketSize.getSeconds(),
                expectedBuckets,
                actualBuckets,
                coverageRatio,
                points
        ));
    }

    private WindowStats buildWindow(Instant start, Instant end, String serviceName, String environment) {
        ApiEventRollupTotals totals = resolveTotals(start, end, serviceName, environment);
        Double avgLatencyMs = totals.latencyCount() == 0 ? null : (double) totals.sumLatencyMs() / (double) totals.latencyCount();

        long alertsTriggered = alertRepository.countTriggeredInWindow(start, end, serviceName, environment);

        return new WindowStats(
                start,
                end,
                totals.totalEvents(),
                totals.count5xx(),
                totals.count4xx(),
                totals.count429(),
                avgLatencyMs,
                alertsTriggered
        );
    }

    private ApiEventRollupTotals resolveTotals(Instant start, Instant end, String serviceName, String environment) {
        if (start == null || end == null || !start.isBefore(end)) {
            return emptyTotals();
        }

        Duration window = Duration.between(start, end);
        RollupBucketType bucketType = resolveBucketType(window);
        Duration bucketSize = bucketType == RollupBucketType.HOUR ? Duration.ofHours(1) : Duration.ofMinutes(1);

        Instant alignedStart = truncate(start, bucketType);
        Instant alignedEnd = truncate(end, bucketType);
        Instant fullStart = start.equals(alignedStart) ? alignedStart : alignedStart.plus(bucketSize);
        Instant fullEnd = end.equals(alignedEnd) ? alignedEnd : alignedEnd;

        if (!fullStart.isBefore(fullEnd)) {
            return aggregateRawTotals(start, end, serviceName, environment);
        }

        if (!hasRollupCoverage(bucketType, fullStart, fullEnd, bucketSize)) {
            return aggregateRawTotals(start, end, serviceName, environment);
        }

        ApiEventRollupTotals totals = emptyTotals();
        if (start.isBefore(fullStart)) {
            totals = addTotals(totals, aggregateRawTotals(start, fullStart, serviceName, environment));
        }

        ApiEventRollupTotals rollupTotals = rollupRepository.sumInWindow(bucketType, fullStart, fullEnd, serviceName, environment);
        totals = addTotals(totals, rollupTotals == null ? emptyTotals() : rollupTotals);

        if (fullEnd.isBefore(end)) {
            totals = addTotals(totals, aggregateRawTotals(fullEnd, end, serviceName, environment));
        }

        return totals;
    }

    private ApiEventRollupTotals aggregateRawTotals(Instant start, Instant end, String serviceName, String environment) {
        if (start == null || end == null || !start.isBefore(end)) {
            return emptyTotals();
        }
        List<ApiEventAggregationRow> rows = apiEventRepository.aggregateInWindow(start, end, serviceName, environment);
        if (rows.isEmpty()) {
            return emptyTotals();
        }

        long totalEvents = 0;
        long count5xx = 0;
        long count4xx = 0;
        long count429 = 0;
        long sumLatencyMs = 0;
        long latencyCount = 0;

        for (ApiEventAggregationRow row : rows) {
            totalEvents += row.totalEvents();
            count5xx += row.count5xx();
            count4xx += row.count4xx();
            count429 += row.count429();
            sumLatencyMs += row.sumLatencyMs();
            latencyCount += row.latencyCount();
        }

        return new ApiEventRollupTotals(totalEvents, count5xx, count4xx, count429, sumLatencyMs, latencyCount);
    }

    private boolean hasRollupCoverage(RollupBucketType bucketType, Instant fullStart, Instant fullEnd, Duration bucketSize) {
        long bucketMillis = bucketSize.toMillis();
        if (bucketMillis <= 0) {
            return false;
        }
        long expectedBuckets = Duration.between(fullStart, fullEnd).toMillis() / bucketMillis;
        if (expectedBuckets <= 0) {
            return false;
        }
        long buckets = rollupRepository.countDistinctBucketStarts(bucketType, fullStart, fullEnd);
        return buckets >= expectedBuckets;
    }

    private ApiEventRollupTotals addTotals(ApiEventRollupTotals left, ApiEventRollupTotals right) {
        return new ApiEventRollupTotals(
                left.totalEvents() + right.totalEvents(),
                left.count5xx() + right.count5xx(),
                left.count4xx() + right.count4xx(),
                left.count429() + right.count429(),
                left.sumLatencyMs() + right.sumLatencyMs(),
                left.latencyCount() + right.latencyCount()
        );
    }

    private ApiEventRollupTotals emptyTotals() {
        return new ApiEventRollupTotals(0, 0, 0, 0, 0, 0);
    }

    private RollupBucketType resolveBucketType(Duration window) {
        return window.compareTo(Duration.ofHours(6)) >= 0 ? RollupBucketType.HOUR : RollupBucketType.MINUTE;
    }

    private Instant truncate(Instant instant, RollupBucketType bucketType) {
        if (instant == null) {
            return null;
        }
        return bucketType == RollupBucketType.HOUR
                ? instant.truncatedTo(ChronoUnit.HOURS)
                : instant.truncatedTo(ChronoUnit.MINUTES);
    }

    private static String normalize(String s) {
        if (s == null) {
            return null;
        }
        String trimmed = s.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    @Schema(description = "最近统计概览响应")
    public record RecentStatsResponse(
            @Schema(description = "当前服务器时间") Instant now,
            @Schema(description = "当前活跃告警数", example = "3") long activeAlerts,
            @Schema(description = "最近 1 小时窗口统计") WindowStats last1h,
            @Schema(description = "最近 24 小时窗口统计") WindowStats last24h
    ) {
    }

    @Schema(description = "统计窗口数据")
    public record WindowStats(
            @Schema(description = "窗口开始时间") Instant start,
            @Schema(description = "窗口结束时间") Instant end,
            @Schema(description = "请求量", example = "1200") long totalEvents,
            @Schema(description = "5xx 数量", example = "12") long count5xx,
            @Schema(description = "4xx 数量", example = "30") long count4xx,
            @Schema(description = "429 数量", example = "2") long count429,
            @Schema(description = "平均延迟（毫秒，可为空）", example = "12.5") Double avgLatencyMs,
            @Schema(description = "窗口内触发告警数", example = "5") long alertsTriggered
    ) {
    }

    @Schema(description = "趋势响应")
    public record TrendResponse(
            @Schema(description = "当前服务器时间") Instant now,
            @Schema(description = "趋势开始时间") Instant start,
            @Schema(description = "趋势结束时间") Instant end,
            @Schema(description = "桶类型", example = "MINUTE") RollupBucketType bucketType,
            @Schema(description = "桶大小（秒）", example = "60") long bucketSeconds,
            @Schema(description = "期望桶数", example = "1440") long expectedBuckets,
            @Schema(description = "实际桶数", example = "1430") long actualBuckets,
            @Schema(description = "覆盖率", example = "0.993") double coverageRatio,
            @Schema(description = "趋势点") List<TrendPoint> points
    ) {
    }

    @Schema(description = "趋势点")
    public record TrendPoint(
            @Schema(description = "桶开始时间") Instant bucketStart,
            @Schema(description = "请求量", example = "50") long totalEvents,
            @Schema(description = "5xx 数量", example = "1") long count5xx,
            @Schema(description = "4xx 数量", example = "2") long count4xx,
            @Schema(description = "429 数量", example = "0") long count429,
            @Schema(description = "平均延迟（毫秒，可为空）", example = "10.2") Double avgLatencyMs
    ) {
    }
}
