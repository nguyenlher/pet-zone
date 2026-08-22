package com.petstore.orderservice.unit.api.consumer;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petstore.orderservice.api.consumer.PaymentEventConsumer;
import com.petstore.orderservice.domain.model.enums.OrderStatus;
import com.petstore.orderservice.domain.service.impl.OrderServiceImpl;

@ExtendWith(MockitoExtension.class)
class PaymentEventConsumerTest {

    @Mock
    private OrderServiceImpl orderService;

    @Mock
    private Acknowledgment acknowledgment;

    private ObjectMapper objectMapper;
    private PaymentEventConsumer paymentEventConsumer;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        paymentEventConsumer = new PaymentEventConsumer(orderService, objectMapper);
    }

    @Test
    @DisplayName("Should successfully handle payment succeeded event with eventId and acknowledge")
    void handlePaymentSucceeded_success_passesEventIdAndAcknowledges() {
        UUID orderId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        String payload = """
        {
            "eventId": "%s",
            "orderId": "%s",
            "paymentId": "%s",
            "transactionId": "TXN-123456",
            "userId": "%s"
        }
        """.formatted(eventId, orderId, paymentId, userId);

        paymentEventConsumer.handlePaymentSucceeded(payload, acknowledgment);

        verify(orderService).updateOrderStatusFromPayment(orderId, OrderStatus.CONFIRM, eventId);
        verify(acknowledgment).acknowledge();
    }

    @Test
    @DisplayName("Should successfully handle payment failed event with eventId and acknowledge")
    void handlePaymentFailed_success_passesEventIdAndAcknowledges() {
        UUID orderId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();

        String payload = """
        {
            "eventId": "%s",
            "orderId": "%s",
            "paymentId": "%s",
            "reason": "Card declined"
        }
        """.formatted(eventId, orderId, paymentId);

        paymentEventConsumer.handlePaymentFailed(payload, acknowledgment);

        verify(orderService).cancelOrderDueToPaymentFailure(orderId, "Card declined", eventId);
        verify(acknowledgment).acknowledge();
    }

    @Test
    @DisplayName("Should throw exception and not acknowledge on invalid json payload")
    void handlePaymentSucceeded_invalidPayload_doesNotAcknowledge() {
        String invalidPayload = "MALFORMED_JSON";

        assertThrows(RuntimeException.class, () ->
            paymentEventConsumer.handlePaymentSucceeded(invalidPayload, acknowledgment)
        );

        verify(acknowledgment, never()).acknowledge();
    }
}
