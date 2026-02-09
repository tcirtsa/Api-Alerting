package com.graduation.apialerting.ops;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "api_event Rollup 运行状态")
public record ApiEventRollupStatus(
        @Schema(description = "当前服务器时间") Instant now,
        @Schema(description = "是否启用 rollup", example = "true") boolean enabled,
        @Schema(description = "保留天数", example = "30") int keepDays,
        @Schema(description = "执行间隔（毫秒）", example = "60000") long fixedDelayMs,
        @Schema(description = "单次最大桶数", example = "120") int maxBucketsPerRun,
        @Schema(description = "分钟桶覆盖状态") ApiEventRollupBucketStatus minute,
        @Schema(description = "小时桶覆盖状态") ApiEventRollupBucketStatus hour
) {
}
