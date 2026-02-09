package com.graduation.apialerting.ingest;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
public class ApiEventRollupService {

    private static final String MARKER_SERVICE = "__rollup__";
    private static final String MARKER_ENVIRONMENT = "__rollup__";

    private final ApiEventRollupProperties props;
    private final ApiEventRepository apiEventRepository;
    private final ApiEventRollupRepository rollupRepository;

    public ApiEventRollupService(
            ApiEventRollupProperties props,
            ApiEventRepository apiEventRepository,
            ApiEventRollupRepository rollupRepository
    ) {
        this.props = props;
        this.apiEventRepository = apiEventRepository;
        this.rollupRepository = rollupRepository;
    }

    @Scheduled(fixedDelayString = "${ops.api-event-rollup.fixed-delay-ms:60000}")
    public void scheduledRollup() {
        if (!props.isEnabled()) {
            return;
        }
        rollupOnce();
    }

    @Transactional
    public void rollupOnce() {
        Instant now = Instant.now();

        rollupBuckets(RollupBucketType.MINUTE, Duration.ofMinutes(1), truncate(now, RollupBucketType.MINUTE));
        rollupBuckets(RollupBucketType.HOUR, Duration.ofHours(1), truncate(now, RollupBucketType.HOUR));

        cleanupOldRollups(now);
    }

    private void rollupBuckets(RollupBucketType bucketType, Duration bucketSize, Instant safeEnd) {
        if (safeEnd == null) {
            return;
        }

        Instant oldestAllowed = safeEnd.minus(props.getKeepDays(), ChronoUnit.DAYS);
        Instant start = resolveStart(bucketType, bucketSize, oldestAllowed);
        if (start == null || !start.isBefore(safeEnd)) {
            return;
        }

        int maxBuckets = Math.max(1, props.getMaxBucketsPerRun());
        int processed = 0;
        Instant cursor = start;
        while (cursor.isBefore(safeEnd) && processed < maxBuckets) {
            Instant end = cursor.plus(bucketSize);
            List<ApiEventAggregationRow> rows = apiEventRepository.aggregateInWindow(cursor, end, null, null);

            rollupRepository.deleteBucket(bucketType, cursor);

            if (rows.isEmpty()) {
                rollupRepository.save(marker(bucketType, cursor));
            } else {
                List<ApiEventRollupEntity> entities = new ArrayList<>(rows.size());
                for (ApiEventAggregationRow row : rows) {
                    entities.add(toEntity(bucketType, cursor, row));
                }
                rollupRepository.saveAll(entities);
            }

            cursor = cursor.plus(bucketSize);
            processed++;
        }
    }

    private Instant resolveStart(RollupBucketType bucketType, Duration bucketSize, Instant oldestAllowed) {
        Instant lastBucket = rollupRepository.maxBucketStart(bucketType);
        Instant start = lastBucket != null ? lastBucket : null;

        if (start == null) {
            Instant minOccurredAt = apiEventRepository.minOccurredAt();
            if (minOccurredAt == null) {
                return null;
            }
            start = truncate(minOccurredAt, bucketType);
        }

        Instant oldestBucket = truncate(oldestAllowed, bucketType);
        if (start.isBefore(oldestBucket)) {
            start = oldestBucket;
        }

        return start;
    }

    private void cleanupOldRollups(Instant now) {
        Instant cutoff = now.minus(props.getKeepDays(), ChronoUnit.DAYS);
        rollupRepository.deleteBefore(cutoff);
    }

    private ApiEventRollupEntity toEntity(RollupBucketType bucketType, Instant bucketStart, ApiEventAggregationRow row) {
        ApiEventRollupEntity entity = new ApiEventRollupEntity();
        entity.setBucketType(bucketType);
        entity.setBucketStart(bucketStart);
        entity.setServiceName(row.serviceName());
        entity.setEnvironment(row.environment());
        entity.setTotalEvents(row.totalEvents());
        entity.setCount5xx(row.count5xx());
        entity.setCount4xx(row.count4xx());
        entity.setCount429(row.count429());
        entity.setSumLatencyMs(row.sumLatencyMs());
        entity.setLatencyCount(row.latencyCount());
        return entity;
    }

    private ApiEventRollupEntity marker(RollupBucketType bucketType, Instant bucketStart) {
        ApiEventRollupEntity entity = new ApiEventRollupEntity();
        entity.setBucketType(bucketType);
        entity.setBucketStart(bucketStart);
        entity.setServiceName(MARKER_SERVICE);
        entity.setEnvironment(MARKER_ENVIRONMENT);
        entity.setTotalEvents(0);
        entity.setCount5xx(0);
        entity.setCount4xx(0);
        entity.setCount429(0);
        entity.setSumLatencyMs(0);
        entity.setLatencyCount(0);
        return entity;
    }

    private Instant truncate(Instant instant, RollupBucketType bucketType) {
        if (instant == null) {
            return null;
        }
        return bucketType == RollupBucketType.HOUR
                ? instant.truncatedTo(ChronoUnit.HOURS)
                : instant.truncatedTo(ChronoUnit.MINUTES);
    }
}
