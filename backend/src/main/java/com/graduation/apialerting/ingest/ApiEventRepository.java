package com.graduation.apialerting.ingest;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

public interface ApiEventRepository extends JpaRepository<ApiEventEntity, Long> {
    long countByServiceNameAndEnvironmentAndHttpMethodAndRouteAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(
            String serviceName,
            String environment,
            String httpMethod,
            String route,
            Instant start,
            Instant end
    );

    long countByServiceNameAndEnvironmentAndHttpMethodAndRouteAndOccurredAtGreaterThanEqualAndOccurredAtLessThanAndStatusCodeGreaterThanEqual(
            String serviceName,
            String environment,
            String httpMethod,
            String route,
            Instant start,
            Instant end,
            Integer statusCode
    );

    long countByServiceNameAndEnvironmentAndHttpMethodAndRouteAndOccurredAtGreaterThanEqualAndOccurredAtLessThanAndStatusCodeGreaterThanEqualAndStatusCodeLessThan(
            String serviceName,
            String environment,
            String httpMethod,
            String route,
            Instant start,
            Instant end,
            Integer statusCodeStart,
            Integer statusCodeEndExclusive
    );

    long countByServiceNameAndEnvironmentAndHttpMethodAndRouteAndOccurredAtGreaterThanEqualAndOccurredAtLessThanAndStatusCode(
            String serviceName,
            String environment,
            String httpMethod,
            String route,
            Instant start,
            Instant end,
            Integer statusCode
    );

    @Transactional
    void deleteByServiceNameAndEnvironment(String serviceName, String environment);

    @Query("""
            select count(e)
            from ApiEventEntity e
            where e.occurredAt >= :start
              and e.occurredAt < :end
              and (:serviceName is null or :serviceName = '' or e.serviceName = :serviceName)
              and (:environment is null or :environment = '' or e.environment = :environment)
            """)
    long countInWindow(
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("serviceName") String serviceName,
            @Param("environment") String environment
    );

    @Query("""
            select count(e)
            from ApiEventEntity e
            where e.occurredAt >= :start
              and e.occurredAt < :end
              and e.statusCode >= 500
              and (:serviceName is null or :serviceName = '' or e.serviceName = :serviceName)
              and (:environment is null or :environment = '' or e.environment = :environment)
            """)
    long count5xxInWindow(
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("serviceName") String serviceName,
            @Param("environment") String environment
    );

    @Query("""
            select count(e)
            from ApiEventEntity e
            where e.occurredAt >= :start
              and e.occurredAt < :end
              and e.statusCode >= 400
              and e.statusCode < 500
              and (:serviceName is null or :serviceName = '' or e.serviceName = :serviceName)
              and (:environment is null or :environment = '' or e.environment = :environment)
            """)
    long count4xxInWindow(
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("serviceName") String serviceName,
            @Param("environment") String environment
    );

    @Query("""
            select count(e)
            from ApiEventEntity e
            where e.occurredAt >= :start
              and e.occurredAt < :end
              and e.statusCode = 429
              and (:serviceName is null or :serviceName = '' or e.serviceName = :serviceName)
              and (:environment is null or :environment = '' or e.environment = :environment)
            """)
    long count429InWindow(
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("serviceName") String serviceName,
            @Param("environment") String environment
    );

    @Query("""
            select avg(e.latencyMs)
            from ApiEventEntity e
            where e.occurredAt >= :start
              and e.occurredAt < :end
              and (:serviceName is null or :serviceName = '' or e.serviceName = :serviceName)
              and (:environment is null or :environment = '' or e.environment = :environment)
              and e.latencyMs is not null
            """)
    Double avgLatencyMsInWindow(
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("serviceName") String serviceName,
            @Param("environment") String environment
    );

    @Query("""
            select avg(e.latencyMs)
            from ApiEventEntity e
            where e.serviceName = :serviceName
              and e.environment = :environment
              and e.httpMethod = :httpMethod
              and e.route = :route
              and e.occurredAt >= :start
              and e.occurredAt < :end
              and e.latencyMs is not null
            """)
    Double avgLatencyMs(
            @Param("serviceName") String serviceName,
            @Param("environment") String environment,
            @Param("httpMethod") String httpMethod,
            @Param("route") String route,
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    @Query("""
            select count(e)
            from ApiEventEntity e
            where e.occurredAt < :cutoff
            """)
    long countBeforeOccurredAt(@Param("cutoff") Instant cutoff);

    @Query("""
            select min(e.occurredAt)
            from ApiEventEntity e
            """)
    Instant minOccurredAt();

    @Query("""
            select max(e.occurredAt)
            from ApiEventEntity e
            """)
    Instant maxOccurredAt();

    @Query("""
            select e.id
            from ApiEventEntity e
            where e.occurredAt < :cutoff
            order by e.occurredAt asc
            """)
    List<Long> findIdsToDeleteBeforeOccurredAt(
            @Param("cutoff") Instant cutoff,
            Pageable pageable
    );

    @Modifying
    @Transactional
    @Query("""
            delete from ApiEventEntity e
            where e.id in :ids
            """)
    int deleteByIdIn(@Param("ids") List<Long> ids);

    @Query("""
            select new com.graduation.apialerting.ingest.ApiEventAggregationRow(
                    e.serviceName,
                    e.environment,
                    count(e),
                    sum(case when e.statusCode >= 500 then 1 else 0 end),
                    sum(case when e.statusCode >= 400 and e.statusCode < 500 then 1 else 0 end),
                    sum(case when e.statusCode = 429 then 1 else 0 end),
                    sum(case when e.latencyMs is null then 0 else e.latencyMs end),
                    sum(case when e.latencyMs is null then 0 else 1 end)
            )
            from ApiEventEntity e
            where e.occurredAt >= :start
              and e.occurredAt < :end
              and (:serviceName is null or :serviceName = '' or e.serviceName = :serviceName)
              and (:environment is null or :environment = '' or e.environment = :environment)
            group by e.serviceName, e.environment
            """)
    List<ApiEventAggregationRow> aggregateInWindow(
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("serviceName") String serviceName,
            @Param("environment") String environment
    );
}
