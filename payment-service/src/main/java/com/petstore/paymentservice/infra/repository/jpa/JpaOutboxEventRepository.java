package com.petstore.paymentservice.infra.repository.jpa;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.petstore.paymentservice.infra.entity.OutboxEventEntity;

@Repository
public interface JpaOutboxEventRepository extends JpaRepository<OutboxEventEntity, UUID> {

    /**
     * Poll pending or retrying outbox events using SKIP LOCKED for concurrent worker scaling.
     * Enforces per-aggregate ordering by skipping events that have older unfinished events for the same aggregate.
     */
    @Query(value = """
        SELECT * FROM outbox_events e
        WHERE e.status IN ('PENDING', 'RETRYING')
          AND e.next_retry_at <= :now
          AND NOT EXISTS (
              SELECT 1 FROM outbox_events e2
              WHERE e2.aggregate_id = e.aggregate_id
                AND e2.created_at < e.created_at
                AND e2.status IN ('PENDING', 'RETRYING')
          )
        ORDER BY e.created_at ASC
        LIMIT :batchSize
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<OutboxEventEntity> findPendingEventsForProcessing(
            @Param("now") Instant now,
            @Param("batchSize") int batchSize
    );

    /**
     * Batch delete old published events beyond retention period.
     */
    @Modifying
    @Query(value = """
        DELETE FROM outbox_events
        WHERE id IN (
            SELECT id FROM outbox_events
            WHERE status = 'PUBLISHED'
              AND sent_at < :cutoff
            LIMIT :limit
        )
        """, nativeQuery = true)
    int deletePublishedEventsOlderThan(@Param("cutoff") Instant cutoff, @Param("limit") int limit);
}
