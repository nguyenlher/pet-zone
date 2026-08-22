package com.petstore.orderservice.infra.repository.jpa;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.petstore.orderservice.infra.entity.ProcessedEventEntity;

@Repository
public interface JpaProcessedEventRepository extends JpaRepository<ProcessedEventEntity, UUID> {

    boolean existsByEventIdAndConsumerName(UUID eventId, String consumerName);

    @Modifying
    @Query(value = """
        DELETE FROM processed_events
        WHERE id IN (
            SELECT id FROM processed_events
            WHERE processed_at < :olderThan
            LIMIT :batchSize
        )
    """, nativeQuery = true)
    int deleteProcessedEventsOlderThan(@Param("olderThan") Instant olderThan, @Param("batchSize") int batchSize);
}
