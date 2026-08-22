package com.petstore.orderservice.infra.publisher;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.petstore.orderservice.domain.model.enums.OutboxStatus;
import com.petstore.orderservice.infra.entity.OutboxEventEntity;
import com.petstore.orderservice.infra.repository.jpa.JpaOutboxEventRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class OrderOutboxPoller {

    private static final int BATCH_SIZE = 25;
    private static final int CLEANUP_BATCH_SIZE = 1000;
    private static final long KAFKA_TIMEOUT_SECONDS = 3L;

    private final JpaOutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${app.outbox.poller.enabled:true}")
    private boolean pollerEnabled = true;

    /**
     * Poll and publish outbox events every second.
     * Uses PostgreSQL SKIP LOCKED for concurrent worker scaling without Redis locks.
     * Transaction timeout of 10 seconds prevents long-running row locks.
     */
    @Scheduled(fixedDelayString = "${app.outbox.poller.delay-ms:1000}")
    @Transactional(timeout = 10)
    public void pollAndPublish() {
        if (!pollerEnabled) {
            return;
        }

        List<OutboxEventEntity> pendingEvents = outboxEventRepository.findPendingEventsForProcessing(
                Instant.now(),
                BATCH_SIZE
        );

        if (pendingEvents.isEmpty()) {
            return;
        }

        log.debug("Found {} pending order outbox events for publishing", pendingEvents.size());

        for (OutboxEventEntity event : pendingEvents) {
            try {
                // Synchronous send with aggregateId (orderId) as partition key for per-aggregate ordering
                kafkaTemplate.send(event.getTopic(), event.getAggregateId(), event.getPayload())
                        .get(KAFKA_TIMEOUT_SECONDS, TimeUnit.SECONDS);

                event.setStatus(OutboxStatus.PUBLISHED);
                event.setSentAt(Instant.now());
                outboxEventRepository.save(event);
                log.debug("Successfully published order outbox event: id={}, topic={}", event.getId(), event.getTopic());

            } catch (Exception e) {
                int nextRetryCount = event.getRetryCount() + 1;
                event.setRetryCount(nextRetryCount);
                event.setLastError(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());

                if (nextRetryCount >= event.getMaxRetries()) {
                    event.setStatus(OutboxStatus.FAILED);
                    log.error("Order outbox event reached MAX_RETRIES. Marked as FAILED: id={}, aggregateId={}, topic={}",
                            event.getId(), event.getAggregateId(), event.getTopic(), e);
                } else {
                    event.setStatus(OutboxStatus.RETRYING);
                    long delaySeconds = Math.min((long) Math.pow(2, nextRetryCount) * 2L, 300L);
                    event.setNextRetryAt(Instant.now().plusSeconds(delaySeconds));
                    log.warn("Failed to publish order outbox event: id={}, topic={}, retryCount={}, nextRetryIn={}s",
                            event.getId(), event.getTopic(), nextRetryCount, delaySeconds, e);
                }

                outboxEventRepository.save(event);

                // Fail-fast: break immediately on broker failure to release database row locks
                log.warn("Aborting remaining order outbox batch due to broker publish failure on event {}", event.getId());
                break;
            }
        }
    }

    /**
     * Nightly cleanup job to batch-delete published outbox events older than 7 days.
     */
    @Scheduled(cron = "${app.outbox.cleanup.cron:0 0 2 * * ?}")
    @Transactional
    public void cleanupOldPublishedEvents() {
        Instant cutoff = Instant.now().minus(7, ChronoUnit.DAYS);
        int totalDeleted = 0;
        int deleted;
        do {
            deleted = outboxEventRepository.deletePublishedEventsOlderThan(cutoff, CLEANUP_BATCH_SIZE);
            totalDeleted += deleted;
        } while (deleted == CLEANUP_BATCH_SIZE);

        if (totalDeleted > 0) {
            log.info("Cleaned up {} published order outbox events older than 7 days", totalDeleted);
        }
    }
}
