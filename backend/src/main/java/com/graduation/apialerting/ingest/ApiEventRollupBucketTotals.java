package com.graduation.apialerting.ingest;

import java.time.Instant;

public record ApiEventRollupBucketTotals(
        Instant bucketStart,
        long totalEvents,
        long count5xx,
        long count4xx,
        long count429,
        long sumLatencyMs,
        long latencyCount
) {
}
