package com.petstore.petservice.domain.service;

import java.util.List;
import java.util.UUID;

public interface OrderEventProcessingService {

    record OrderItemCommand(String itemType, UUID itemId, Integer quantity) {}
    record OrderCancelledCommand(UUID orderId, UUID eventId, List<OrderItemCommand> items) {}
    record OrderConfirmedCommand(UUID orderId, UUID eventId, List<OrderItemCommand> items) {}

    void processOrderCancelled(OrderCancelledCommand command);
    void processOrderConfirmed(OrderConfirmedCommand command);
}
