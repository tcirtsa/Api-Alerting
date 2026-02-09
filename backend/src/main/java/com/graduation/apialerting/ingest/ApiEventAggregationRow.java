package com.graduation.apialerting.ingest;

public record ApiEventAggregationRow(
        String serviceName,
        String environment,
        long totalEvents,
        long count5xx,
        long count4xx,
        long count429,
        long sumLatencyMs,
        long latencyCount
) {
}
