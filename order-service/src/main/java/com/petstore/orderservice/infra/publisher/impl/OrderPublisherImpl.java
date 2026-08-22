package com.petstore.orderservice.infra.publisher.impl;

import java.time.Instant;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.petstore.orderservice.domain.model.Order;
import com.petstore.orderservice.domain.publisher.OrderPublisher;
import com.petstore.orderservice.domain.service.OrderOutboxService;
import com.petstore.orderservice.infra.publisher.message.OrderCancelledMessage;
import com.petstore.orderservice.infra.publisher.message.OrderConfirmedMessage;
import com.petstore.orderservice.infra.publisher.message.OrderCreatedMessage;
import com.petstore.orderservice.infra.publisher.message.OrderItemMessage;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderPublisherImpl implements OrderPublisher {

    private static final String AGGREGATE_TYPE = "ORDER";

    private final OrderOutboxService orderOutboxService;

    @Value("${app.kafka.topics.order.created:order.created}")
    private String orderCreatedTopic;

    @Value("${app.kafka.topics.order.confirmed:order.confirmed}")
    private String orderConfirmedTopic;

    @Value("${app.kafka.topics.order.cancelled:order.cancelled}")
    private String orderCancelledTopic;

    @Override
    public void publishOrderCreated(Order order) {
        UUID eventId = UUID.randomUUID();
        OrderCreatedMessage message = OrderCreatedMessage.builder()
                .eventId(eventId)
                .timestamp(Instant.now())
                .orderId(order.getId())
                .userId(order.getUserId())
                .items(order.getItems().stream()
                        .map(item -> OrderItemMessage.builder()
                                .itemType(item.getItemType())
                                .itemId(item.getItemId())
                                .itemName(item.getItemName())
                                .quantity(item.getQuantity())
                                .unitPrice(item.getUnitPrice())
                                .subtotalAmount(item.getSubtotalAmount())
                                .build())
                        .collect(Collectors.toList()))
                .totalAmount(order.getTotalAmount())
                .status(order.getStatus().name())
                .createdAt(order.getCreatedAt())
                .build();

        orderOutboxService.recordEvent(
                AGGREGATE_TYPE,
                order.getId().toString(),
                orderCreatedTopic,
                orderCreatedTopic,
                message,
                null
        );
        log.info("Recorded order created outbox event: eventId={}, orderId={}", eventId, order.getId());
    }

    @Override
    public void publishOrderConfirmed(Order order) {
        UUID eventId = UUID.randomUUID();
        OrderConfirmedMessage message = OrderConfirmedMessage.builder()
                .eventId(eventId)
                .timestamp(Instant.now())
                .orderId(order.getId())
                .userId(order.getUserId())
                .status(order.getStatus().name())
                .confirmedAt(order.getUpdatedAt())
                .items(order.getItems() != null ? order.getItems().stream()
                        .map(item -> OrderItemMessage.builder()
                                .itemType(item.getItemType())
                                .itemId(item.getItemId())
                                .itemName(item.getItemName())
                                .quantity(item.getQuantity())
                                .unitPrice(item.getUnitPrice())
                                .subtotalAmount(item.getSubtotalAmount())
                                .build())
                        .collect(Collectors.toList()) : null)
                .build();

        orderOutboxService.recordEvent(
                AGGREGATE_TYPE,
                order.getId().toString(),
                orderConfirmedTopic,
                orderConfirmedTopic,
                message,
                null
        );
        log.info("Recorded order confirmed outbox event: eventId={}, orderId={}", eventId, order.getId());
    }

    @Override
    public void publishOrderCancelled(Order order, String reason) {
        UUID eventId = UUID.randomUUID();
        OrderCancelledMessage message = OrderCancelledMessage.builder()
                .eventId(eventId)
                .timestamp(Instant.now())
                .orderId(order.getId())
                .userId(order.getUserId())
                .reason(reason)
                .status(order.getStatus().name())
                .cancelledAt(order.getUpdatedAt())
                .items(order.getItems() != null ? order.getItems().stream()
                        .map(item -> OrderItemMessage.builder()
                                .itemType(item.getItemType())
                                .itemId(item.getItemId())
                                .itemName(item.getItemName())
                                .quantity(item.getQuantity())
                                .unitPrice(item.getUnitPrice())
                                .subtotalAmount(item.getSubtotalAmount())
                                .build())
                        .collect(Collectors.toList()) : null)
                .build();

        orderOutboxService.recordEvent(
                AGGREGATE_TYPE,
                order.getId().toString(),
                orderCancelledTopic,
                orderCancelledTopic,
                message,
                null
        );
        log.info("Recorded order cancelled outbox event: eventId={}, orderId={}", eventId, order.getId());
    }
}

