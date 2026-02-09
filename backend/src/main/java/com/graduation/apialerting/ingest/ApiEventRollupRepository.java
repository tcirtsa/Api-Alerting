package com.graduation.apialerting.ingest;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

public interface ApiEventRollupRepository extends JpaRepository<ApiEventRollupEntity, Long> {

    @Query("""
            select new com.graduation.apialerting.ingest.ApiEventRollupTotals(
                    coalesce(sum(r.totalEvents), 0),
                    coalesce(sum(r.count5xx), 0),
                    coalesce(sum(r.count4xx), 0),
                    coalesce(sum(r.count429), 0),
                    coalesce(sum(r.sumLatencyMs), 0),
                    coalesce(sum(r.latencyCount), 0)
            )
            from ApiEventRollupEntity r
            where r.bucketType = :bucketType
              and r.bucketStart >= :start
              and r.bucketStart < :end
              and (:serviceName is null or :serviceName = '' or r.serviceName = :serviceName)
              and (:environment is null or :environment = '' or r.environment = :environment)
            """)
    ApiEventRollupTotals sumInWindow(
            @Param("bucketType") RollupBucketType bucketType,
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("serviceName") String serviceName,
            @Param("environment") String environment
    );

    @Query("""
            select new com.graduation.apialerting.ingest.ApiEventRollupBucketTotals(
                    r.bucketStart,
                    coalesce(sum(r.totalEvents), 0),
                    coalesce(sum(r.count5xx), 0),
                    coalesce(sum(r.count4xx), 0),
                    coalesce(sum(r.count429), 0),
                    coalesce(sum(r.sumLatencyMs), 0),
                    coalesce(sum(r.latencyCount), 0)
            )
            from ApiEventRollupEntity r
            where r.bucketType = :bucketType
              and r.bucketStart >= :start
              and r.bucketStart < :end
              and (:serviceName is null or :serviceName = '' or r.serviceName = :serviceName)
              and (:environment is null or :environment = '' or r.environment = :environment)
            group by r.bucketStart
            order by r.bucketStart asc
            """)
    java.util.List<ApiEventRollupBucketTotals> sumBucketsInWindow(
            @Param("bucketType") RollupBucketType bucketType,
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("serviceName") String serviceName,
            @Param("environment") String environment
    );

    @Query("""
            select max(r.bucketStart)
            from ApiEventRollupEntity r
            where r.bucketType = :bucketType
            """)
    Instant maxBucketStart(@Param("bucketType") RollupBucketType bucketType);

    @Query("""
            select min(r.bucketStart)
            from ApiEventRollupEntity r
            where r.bucketType = :bucketType
            """)
    Instant minBucketStart(@Param("bucketType") RollupBucketType bucketType);

    @Modifying
    @Transactional
    @Query("""
            delete from ApiEventRollupEntity r
            where r.bucketType = :bucketType
              and r.bucketStart = :bucketStart
            """)
    int deleteBucket(
            @Param("bucketType") RollupBucketType bucketType,
            @Param("bucketStart") Instant bucketStart
    );

    @Query("""
            select count(distinct r.bucketStart)
            from ApiEventRollupEntity r
            where r.bucketType = :bucketType
              and r.bucketStart >= :start
              and r.bucketStart < :end
            """)
    long countDistinctBucketStarts(
            @Param("bucketType") RollupBucketType bucketType,
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    @Modifying
    @Transactional
    @Query("""
            delete from ApiEventRollupEntity r
            where r.bucketStart < :cutoff
            """)
    int deleteBefore(@Param("cutoff") Instant cutoff);
}
