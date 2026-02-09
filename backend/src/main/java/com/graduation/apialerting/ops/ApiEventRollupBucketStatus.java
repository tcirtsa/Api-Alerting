package com.graduation.apialerting.ops;

import com.graduation.apialerting.ingest.RollupBucketType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "api_event rollup 单桶类型覆盖状态")
public record ApiEventRollupBucketStatus(
        @Schema(description = "桶类型", example = "MINUTE") RollupBucketType bucketType,
        @Schema(description = "覆盖开始时间") Instant coverageStart,
        @Schema(description = "覆盖结束时间") Instant coverageEnd,
        @Schema(description = "期望桶数量", example = "1440") long expectedBuckets,
        @Schema(description = "实际桶数量", example = "1430") long actualBuckets,
        @Schema(description = "覆盖率 = 实际/期望", example = "0.993") double coverageRatio,
        @Schema(description = "最早桶开始时间（可为空）") Instant minBucketStart,
        @Schema(description = "最晚桶开始时间（可为空）") Instant maxBucketStart,
        @Schema(description = "最近桶开始时间（可为空）") Instant latestBucketStart,
        @Schema(description = "桶落后秒数（-1 表示未知）", example = "0") long lagSeconds
) {
}
