package com.graduation.apialerting.notification;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface NotificationDlqRepository
    extends JpaRepository<NotificationDlqEntity, Long>
{
    List<NotificationDlqEntity> findByResolved(boolean resolved, Sort sort);

    List<NotificationDlqEntity> findByResolved(
        boolean resolved,
        Pageable pageable
    );

    long countByResolved(boolean resolved);

    @Modifying
    @Transactional
    @Query(
        """
        update NotificationDlqEntity e
        set e.resolved = true,
            e.resolvedAt = :now
        where e.resolved = false
        """
    )
    int resolveAll(@Param("now") Instant now);
}
