package com.petstore.petservice.api.consumer;

import java.util.List;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petstore.petservice.api.consumer.message.OrderCancelledMessage;
import com.petstore.petservice.api.consumer.message.OrderConfirmedMessage;
import com.petstore.petservice.domain.service.OrderEventProcessingService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class OrderEventConsumer {
    
    private final OrderEventProcessingService orderEventProcessingService;
    private final ObjectMapper objectMapper;
    
    @KafkaListener(
        topics = "${app.kafka.topics.order.cancelled:order.cancelled}",
        groupId = "${spring.kafka.consumer.group-id:pet-service-group}"
    )
    public void handleOrderCancelled(@Payload String payload, Acknowledgment acknowledgment) {
        try {
            OrderCancelledMessage message = objectMapper.readValue(payload, OrderCancelledMessage.class);
            log.info("Received order cancelled event - orderId: {}, eventId: {}", message.getOrderId(), message.getEventId());

            List<OrderEventProcessingService.OrderItemCommand> items = message.getItems() == null ? List.of() :
                    message.getItems().stream()
                            .map(item -> new OrderEventProcessingService.OrderItemCommand(
                                    item.getItemType(),
                                    item.getItemId(),
                                    item.getQuantity()))
                            .toList();

            orderEventProcessingService.processOrderCancelled(
                    new OrderEventProcessingService.OrderCancelledCommand(message.getOrderId(), message.getEventId(), items)
            );

            acknowledgment.acknowledge();
            log.info("Successfully processed order cancelled event - orderId: {}", message.getOrderId());
            
        } catch (Exception e) {
            log.error("Failed to process order cancelled event: {}", payload, e);
            throw new RuntimeException("Failed to process order cancelled event", e);
        }
    }

    @KafkaListener(
        topics = "${app.kafka.topics.order.confirmed:order.confirmed}",
        groupId = "${spring.kafka.consumer.group-id:pet-service-group}"
    )
    public void handleOrderConfirmed(@Payload String payload, Acknowledgment acknowledgment) {
        try {
            OrderConfirmedMessage message = objectMapper.readValue(payload, OrderConfirmedMessage.class);
            log.info("Received order confirmed event - orderId: {}, eventId: {}", message.getOrderId(), message.getEventId());

            List<OrderEventProcessingService.OrderItemCommand> items = message.getItems() == null ? List.of() :
                    message.getItems().stream()
                            .map(item -> new OrderEventProcessingService.OrderItemCommand(
                                    item.getItemType(),
                                    item.getItemId(),
                                    item.getQuantity()))
                            .toList();

            orderEventProcessingService.processOrderConfirmed(
                    new OrderEventProcessingService.OrderConfirmedCommand(message.getOrderId(), message.getEventId(), items)
            );

            acknowledgment.acknowledge();
            log.info("Successfully processed order confirmed event - orderId: {}", message.getOrderId());

        } catch (Exception e) {
            log.error("Failed to process order confirmed event: {}", payload, e);
            throw new RuntimeException("Failed to process order confirmed event", e);
        }
    }
}
