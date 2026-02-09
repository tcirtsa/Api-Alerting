package com.graduation.apialerting.ingest;

public record ApiEventRollupTotals(
        long totalEvents,
        long count5xx,
        long count4xx,
        long count429,
        long sumLatencyMs,
        long latencyCount
) {
}
