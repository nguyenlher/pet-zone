package com.petstore.orderservice.unit.infra.publisher;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import org.mockito.Mock;
import static org.mockito.Mockito.verify;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.petstore.orderservice.domain.model.Order;
import com.petstore.orderservice.domain.model.OrderItem;
import com.petstore.orderservice.domain.model.enums.ItemType;
import com.petstore.orderservice.domain.model.enums.OrderStatus;
import com.petstore.orderservice.domain.service.OrderOutboxService;
import com.petstore.orderservice.infra.publisher.impl.OrderPublisherImpl;

@ExtendWith(MockitoExtension.class)
class OrderPublisherImplTest {

    @Mock
    private OrderOutboxService orderOutboxService;

    private OrderPublisherImpl orderPublisher;

    @BeforeEach
    void setUp() {
        orderPublisher = new OrderPublisherImpl(orderOutboxService);
        ReflectionTestUtils.setField(orderPublisher, "orderCreatedTopic", "order.created");
        ReflectionTestUtils.setField(orderPublisher, "orderConfirmedTopic", "order.confirmed");
        ReflectionTestUtils.setField(orderPublisher, "orderCancelledTopic", "order.cancelled");
    }

    @Test
    @DisplayName("publishOrderCreated records outbox event with ORDER aggregate type")
    void publishOrderCreated_recordsOutboxEvent() {
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Order order = Order.builder()
                .id(orderId)
                .userId(userId)
                .status(OrderStatus.PENDING)
                .totalAmount(100.0)
                .createdAt(LocalDateTime.now())
                .items(List.of(
                        OrderItem.builder()
                                .itemType(ItemType.PRODUCT)
                                .itemId(UUID.randomUUID())
                                .itemName("Test Product")
                                .quantity(1)
                                .unitPrice(100.0)
                                .subtotalAmount(100.0)
                                .build()
                ))
                .build();

        orderPublisher.publishOrderCreated(order);

        verify(orderOutboxService).recordEvent(
                eq("ORDER"),
                eq(orderId.toString()),
                eq("order.created"),
                eq("order.created"),
                any(),
                isNull()
        );
    }

    @Test
    @DisplayName("publishOrderConfirmed records outbox event")
    void publishOrderConfirmed_recordsOutboxEvent() {
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Order order = Order.builder()
                .id(orderId)
                .userId(userId)
                .status(OrderStatus.CONFIRM)
                .totalAmount(100.0)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        orderPublisher.publishOrderConfirmed(order);

        verify(orderOutboxService).recordEvent(
                eq("ORDER"),
                eq(orderId.toString()),
                eq("order.confirmed"),
                eq("order.confirmed"),
                any(),
                isNull()
        );
    }

    @Test
    @DisplayName("publishOrderCancelled records outbox event")
    void publishOrderCancelled_recordsOutboxEvent() {
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Order order = Order.builder()
                .id(orderId)
                .userId(userId)
                .status(OrderStatus.CANCELLED)
                .totalAmount(100.0)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        orderPublisher.publishOrderCancelled(order, "PAYMENT_FAILED");

        verify(orderOutboxService).recordEvent(
                eq("ORDER"),
                eq(orderId.toString()),
                eq("order.cancelled"),
                eq("order.cancelled"),
                any(),
                isNull()
        );
    }
}
