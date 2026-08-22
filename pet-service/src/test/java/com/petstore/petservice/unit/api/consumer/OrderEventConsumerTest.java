package com.petstore.petservice.unit.api.consumer;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.mockito.Mock;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petstore.petservice.api.consumer.OrderEventConsumer;
import com.petstore.petservice.domain.service.OrderEventProcessingService;

@ExtendWith(MockitoExtension.class)
class OrderEventConsumerTest {

    @Mock
    private OrderEventProcessingService orderEventProcessingService;

    @Mock
    private Acknowledgment acknowledgment;

    private ObjectMapper objectMapper;
    private OrderEventConsumer orderEventConsumer;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        orderEventConsumer = new OrderEventConsumer(orderEventProcessingService, objectMapper);
    }

    @Test
    @DisplayName("Should successfully deserialize order-cancelled message and delegate to processing service")
    void handleOrderCancelled_success_delegatesToProcessingService() {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();

        String payload = """
        {
            "orderId": "%s",
            "userId": "%s",
            "reason": "Payment timeout - order cancelled after 30 minutes",
            "status": "CANCELLED",
            "cancelledAt": "2026-09-20T12:00:00",
            "items": [
                {
                    "itemType": "PRODUCT",
                    "itemId": "%s",
                    "itemName": "Dog Food Premium",
                    "quantity": 3,
                    "unitPrice": 25.0,
                    "subtotalAmount": 75.0
                },
                {
                    "itemType": "PET",
                    "itemId": "%s",
                    "itemName": "Golden Retriever Puppy",
                    "quantity": 1,
                    "unitPrice": 500.0,
                    "subtotalAmount": 500.0
                }
            ]
        }
        """.formatted(orderId, UUID.randomUUID(), productId, petId);

        orderEventConsumer.handleOrderCancelled(payload, acknowledgment);

        verify(orderEventProcessingService).processOrderCancelled(any());
        verify(acknowledgment).acknowledge();
    }

    @Test
    @DisplayName("Should successfully deserialize order-confirmed message and delegate to processing service")
    void handleOrderConfirmed_success_delegatesToProcessingService() {
        UUID orderId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();

        String payload = """
        {
            "orderId": "%s",
            "userId": "%s",
            "status": "CONFIRM",
            "confirmedAt": "2026-09-20T12:00:00",
            "items": [
                {
                    "itemType": "PET",
                    "itemId": "%s",
                    "itemName": "Golden Retriever Puppy",
                    "quantity": 1
                }
            ]
        }
        """.formatted(orderId, UUID.randomUUID(), petId);

        orderEventConsumer.handleOrderConfirmed(payload, acknowledgment);

        verify(orderEventProcessingService).processOrderConfirmed(any());
        verify(acknowledgment).acknowledge();
    }

    @Test
    @DisplayName("Should throw exception and not acknowledge when deserialization fails")
    void handleOrderCancelled_invalidPayload_doesNotAcknowledge() {
        String corruptPayload = "INVALID_JSON";

        assertThrows(RuntimeException.class, () -> 
            orderEventConsumer.handleOrderCancelled(corruptPayload, acknowledgment)
        );

        verify(orderEventProcessingService, never()).processOrderCancelled(any());
        verify(acknowledgment, never()).acknowledge();
    }
}

