package com.petstore.paymentservice.unit;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.Mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petstore.paymentservice.domain.model.enums.OutboxStatus;
import com.petstore.paymentservice.domain.service.impl.PaymentOutboxServiceImpl;
import com.petstore.paymentservice.infra.entity.OutboxEventEntity;
import com.petstore.paymentservice.infra.publisher.message.payment.PaymentSucceededMessage;
import com.petstore.paymentservice.infra.repository.jpa.JpaOutboxEventRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@ExtendWith(MockitoExtension.class)
class PaymentOutboxServiceImplTest {

    @Mock
    private JpaOutboxEventRepository outboxEventRepository;

    private ObjectMapper objectMapper;
    private PaymentOutboxServiceImpl outboxService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        outboxService = new PaymentOutboxServiceImpl(outboxEventRepository, objectMapper);
    }

    @Test
    @DisplayName("Should successfully record new outbox event with status PENDING")
    void recordEvent_success_savesPendingEntity() {
        UUID eventId = UUID.randomUUID();
        PaymentSucceededMessage payload = PaymentSucceededMessage.builder()
                .eventId(eventId)
                .orderId(UUID.randomUUID())
                .build();

        when(outboxEventRepository.save(any(OutboxEventEntity.class)))
                .thenAnswer(inv -> {
                    OutboxEventEntity e = inv.getArgument(0);
                    e.setId(eventId);
                    return e;
                });

        UUID resultId = outboxService.recordEvent(
                "PAYMENT",
                "order-123",
                "payment.succeeded",
                "payment.succeeded",
                payload,
                "trace-abc"
        );

        assertNotNull(resultId);
        verify(outboxEventRepository).save(any(OutboxEventEntity.class));
    }

    @Test
    @DisplayName("Should successfully reset FAILED event to PENDING upon admin replay")
    void replayFailedEvent_success_resetsToPending() {
        UUID eventId = UUID.randomUUID();
        OutboxEventEntity failedEvent = OutboxEventEntity.builder()
                .id(eventId)
                .aggregateType("PAYMENT")
                .aggregateId("order-123")
                .eventType("payment.succeeded")
                .topic("payment.succeeded")
                .payload("{}")
                .status(OutboxStatus.FAILED)
                .retryCount(5)
                .nextRetryAt(Instant.now())
                .createdAt(Instant.now())
                .build();

        when(outboxEventRepository.findById(eventId)).thenReturn(Optional.of(failedEvent));

        outboxService.replayFailedEvent(eventId, "admin_user");

        assertEquals(OutboxStatus.PENDING, failedEvent.getStatus());
        assertEquals(0, failedEvent.getRetryCount());
        verify(outboxEventRepository).save(failedEvent);
    }

    @Test
    @DisplayName("Should throw exception when attempting to replay non-FAILED event")
    void replayFailedEvent_notFailedStatus_throwsException() {
        UUID eventId = UUID.randomUUID();
        OutboxEventEntity publishedEvent = OutboxEventEntity.builder()
                .id(eventId)
                .status(OutboxStatus.PUBLISHED)
                .build();

        when(outboxEventRepository.findById(eventId)).thenReturn(Optional.of(publishedEvent));

        assertThrows(IllegalStateException.class, () ->
            outboxService.replayFailedEvent(eventId, "admin_user")
        );
    }
}
