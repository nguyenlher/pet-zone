package com.petstore.orderservice.infra.worker;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.petstore.orderservice.infra.repository.jpa.JpaProcessedEventRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Scheduled job to purge aged idempotent consumer records from processed_events table.
 * Keeps table size bounded without degrading query performance.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ProcessedEventsCleanupJob {

    private static final int BATCH_SIZE = 1000;

    private final JpaProcessedEventRepository processedEventRepository;

    @Value("${app.processed-events.retention-days:30}")
    private int retentionDays = 30;

    /**
     * Nightly job running at 02:30 AM to delete processed event records older than retentionDays (default 30 days).
     */
    @Scheduled(cron = "${app.processed-events.cleanup.cron:0 30 2 * * ?}")
    @Transactional
    public void cleanupOldProcessedEvents() {
        Instant cutoff = Instant.now().minus(retentionDays, ChronoUnit.DAYS);
        int totalDeleted = 0;
        int deleted;

        do {
            deleted = processedEventRepository.deleteProcessedEventsOlderThan(cutoff, BATCH_SIZE);
            totalDeleted += deleted;
        } while (deleted == BATCH_SIZE);

        if (totalDeleted > 0) {
            log.info("Cleaned up {} expired processed events older than {} days", totalDeleted, retentionDays);
        }
    }
}
