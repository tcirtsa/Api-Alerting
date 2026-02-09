package com.graduation.apialerting.ops;

import com.graduation.apialerting.ingest.ApiEventRollupProperties;
import com.graduation.apialerting.ingest.ApiEventRollupRepository;
import com.graduation.apialerting.ingest.RollupBucketType;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class ApiEventRollupOpsService {

    private final ApiEventRollupProperties props;
    private final ApiEventRollupRepository rollupRepository;

    public ApiEventRollupOpsService(ApiEventRollupProperties props, ApiEventRollupRepository rollupRepository) {
        this.props = props;
        this.rollupRepository = rollupRepository;
    }

    public ApiEventRollupStatus getStatus() {
        Instant now = Instant.now();
        return new ApiEventRollupStatus(
                now,
                props.isEnabled(),
                props.getKeepDays(),
                props.getFixedDelayMs(),
                props.getMaxBucketsPerRun(),
                buildBucketStatus(RollupBucketType.MINUTE, Duration.ofMinutes(1), now),
                buildBucketStatus(RollupBucketType.HOUR, Duration.ofHours(1), now)
        );
    }

    private ApiEventRollupBucketStatus buildBucketStatus(RollupBucketType bucketType, Duration bucketSize, Instant now) {
        Instant coverageEnd = truncate(now, bucketType);
        Instant coverageStart = truncate(coverageEnd.minus(props.getKeepDays(), ChronoUnit.DAYS), bucketType);

        long bucketMillis = bucketSize.toMillis();
        long expectedBuckets = 0;
        long actualBuckets = 0;
        if (bucketMillis > 0 && coverageStart.isBefore(coverageEnd)) {
            expectedBuckets = Duration.between(coverageStart, coverageEnd).toMillis() / bucketMillis;
            if (expectedBuckets > 0) {
                actualBuckets = rollupRepository.countDistinctBucketStarts(bucketType, coverageStart, coverageEnd);
            }
        }

        double coverageRatio = expectedBuckets == 0 ? 0.0 : (double) actualBuckets / (double) expectedBuckets;

        Instant minBucketStart = rollupRepository.minBucketStart(bucketType);
        Instant maxBucketStart = rollupRepository.maxBucketStart(bucketType);
        Instant latestBucketStart = maxBucketStart;
        long lagSeconds = -1;
        if (latestBucketStart != null) {
            Instant expectedEnd = latestBucketStart.plus(bucketSize);
            lagSeconds = expectedEnd.isAfter(now) ? 0 : Duration.between(expectedEnd, now).getSeconds();
        }

        return new ApiEventRollupBucketStatus(
                bucketType,
                coverageStart,
                coverageEnd,
                expectedBuckets,
                actualBuckets,
                coverageRatio,
                minBucketStart,
                maxBucketStart,
                latestBucketStart,
                lagSeconds
        );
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
