package com.petstore.orderservice.unit.infra.worker;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.petstore.orderservice.infra.repository.jpa.JpaProcessedEventRepository;
import com.petstore.orderservice.infra.worker.ProcessedEventsCleanupJob;

@ExtendWith(MockitoExtension.class)
class ProcessedEventsCleanupJobTest {

    @Mock
    private JpaProcessedEventRepository processedEventRepository;

    @InjectMocks
    private ProcessedEventsCleanupJob cleanupJob;

    @Test
    @DisplayName("Should batch delete expired processed events until fewer than BATCH_SIZE are deleted")
    void cleanupOldProcessedEvents_loopsUntilEmpty() {
        when(processedEventRepository.deleteProcessedEventsOlderThan(any(Instant.class), eq(1000)))
                .thenReturn(1000)
                .thenReturn(350);

        cleanupJob.cleanupOldProcessedEvents();

        verify(processedEventRepository, times(2)).deleteProcessedEventsOlderThan(any(Instant.class), eq(1000));
    }

    @Test
    @DisplayName("Should terminate cleanly when no records need deletion")
    void cleanupOldProcessedEvents_noRecords() {
        when(processedEventRepository.deleteProcessedEventsOlderThan(any(Instant.class), eq(1000)))
                .thenReturn(0);

        cleanupJob.cleanupOldProcessedEvents();

        verify(processedEventRepository, times(1)).deleteProcessedEventsOlderThan(any(Instant.class), eq(1000));
    }
}
