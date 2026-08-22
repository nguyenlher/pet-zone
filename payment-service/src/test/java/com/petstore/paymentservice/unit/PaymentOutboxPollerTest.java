package com.petstore.paymentservice.unit;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import com.petstore.paymentservice.domain.model.enums.OutboxStatus;
import com.petstore.paymentservice.infra.entity.OutboxEventEntity;
import com.petstore.paymentservice.infra.publisher.PaymentOutboxPoller;
import com.petstore.paymentservice.infra.repository.jpa.JpaOutboxEventRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MockitoExtension.class)
class PaymentOutboxPollerTest {

    @Mock
    private JpaOutboxEventRepository outboxEventRepository;

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    private PaymentOutboxPoller poller;

    @BeforeEach
    void setUp() {
        poller = new PaymentOutboxPoller(outboxEventRepository, kafkaTemplate);
    }

    @Test
    @DisplayName("Should publish pending event, update status to PUBLISHED, and set sentAt")
    void pollAndPublish_success_publishesAndUpdatesStatus() {
        UUID eventId = UUID.randomUUID();
        OutboxEventEntity event = OutboxEventEntity.builder()
                .id(eventId)
                .aggregateType("PAYMENT")
                .aggregateId("order-123")
                .eventType("payment.succeeded")
                .topic("payment.succeeded")
                .payload("{\"orderId\":\"order-123\"}")
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .maxRetries(5)
                .nextRetryAt(Instant.now())
                .createdAt(Instant.now())
                .build();

        when(outboxEventRepository.findPendingEventsForProcessing(any(Instant.class), eq(25)))
                .thenReturn(List.of(event));

        CompletableFuture<SendResult<String, Object>> future = CompletableFuture.completedFuture(null);
        when(kafkaTemplate.send(eq("payment.succeeded"), eq("order-123"), eq("{\"orderId\":\"order-123\"}")))
                .thenReturn(future);

        poller.pollAndPublish();

        assertEquals(OutboxStatus.PUBLISHED, event.getStatus());
        assertNotNull(event.getSentAt());
        verify(outboxEventRepository).save(event);
    }

    @Test
    @DisplayName("Should handle broker timeout, set RETRYING with exponential backoff, and abort batch immediately")
    void pollAndPublish_brokerFailure_retriesAndAbortsBatch() {
        UUID event1Id = UUID.randomUUID();
        UUID event2Id = UUID.randomUUID();

        OutboxEventEntity event1 = OutboxEventEntity.builder()
                .id(event1Id)
                .aggregateType("PAYMENT")
                .aggregateId("order-1")
                .eventType("payment.succeeded")
                .topic("payment.succeeded")
                .payload("{\"orderId\":\"order-1\"}")
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .maxRetries(5)
                .nextRetryAt(Instant.now())
                .createdAt(Instant.now())
                .build();

        OutboxEventEntity event2 = OutboxEventEntity.builder()
                .id(event2Id)
                .aggregateType("PAYMENT")
                .aggregateId("order-2")
                .eventType("payment.succeeded")
                .topic("payment.succeeded")
                .payload("{\"orderId\":\"order-2\"}")
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .maxRetries(5)
                .nextRetryAt(Instant.now())
                .createdAt(Instant.now())
                .build();

        when(outboxEventRepository.findPendingEventsForProcessing(any(Instant.class), eq(25)))
                .thenReturn(List.of(event1, event2));

        CompletableFuture<SendResult<String, Object>> failedFuture = new CompletableFuture<>();
        failedFuture.completeExceptionally(new TimeoutException("Kafka broker unreachable"));

        when(kafkaTemplate.send(eq("payment.succeeded"), eq("order-1"), any()))
                .thenReturn(failedFuture);

        poller.pollAndPublish();

        assertEquals(OutboxStatus.RETRYING, event1.getStatus());
        assertEquals(1, event1.getRetryCount());
        assertTrue(event1.getNextRetryAt().isAfter(Instant.now()));
        verify(outboxEventRepository).save(event1);

        // Fail-fast verification: event2 must NOT be sent or saved
        verify(kafkaTemplate, never()).send(eq("payment.succeeded"), eq("order-2"), any());
        verify(outboxEventRepository, never()).save(event2);
    }

    @Test
    @DisplayName("Should mark event as FAILED when max retries exceeded")
    void pollAndPublish_maxRetriesExceeded_marksFailed() {
        UUID eventId = UUID.randomUUID();
        OutboxEventEntity event = OutboxEventEntity.builder()
                .id(eventId)
                .aggregateType("PAYMENT")
                .aggregateId("order-failed")
                .eventType("payment.succeeded")
                .topic("payment.succeeded")
                .payload("{\"orderId\":\"order-failed\"}")
                .status(OutboxStatus.RETRYING)
                .retryCount(4)
                .maxRetries(5)
                .nextRetryAt(Instant.now())
                .createdAt(Instant.now())
                .build();

        when(outboxEventRepository.findPendingEventsForProcessing(any(Instant.class), eq(25)))
                .thenReturn(List.of(event));

        CompletableFuture<SendResult<String, Object>> failedFuture = new CompletableFuture<>();
        failedFuture.completeExceptionally(new RuntimeException("Broker rejected message"));

        when(kafkaTemplate.send(any(), any(), any())).thenReturn(failedFuture);

        poller.pollAndPublish();

        assertEquals(OutboxStatus.FAILED, event.getStatus());
        assertEquals(5, event.getRetryCount());
        verify(outboxEventRepository).save(event);
    }

    @Test
    @DisplayName("Should batch delete published events older than 7 days during cleanup")
    void cleanupOldPublishedEvents_deletesOldRecords() {
        when(outboxEventRepository.deletePublishedEventsOlderThan(any(Instant.class), eq(1000)))
                .thenReturn(15);

        poller.cleanupOldPublishedEvents();

        verify(outboxEventRepository).deletePublishedEventsOlderThan(any(Instant.class), eq(1000));
    }
}
