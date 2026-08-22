package com.petstore.petservice.domain.service;

import com.petstore.petservice.api.consumer.message.OrderCancelledMessage;
import com.petstore.petservice.api.consumer.message.OrderConfirmedMessage;

public interface OrderEventProcessingService {

    /**
     * Process order cancelled event idempotently.
     * Restores stock and pet availability only once per event.
     *
     * @param message the cancellation message
     */
    void processOrderCancelled(OrderCancelledMessage message);

    /**
     * Process order confirmed event idempotently.
     * Confirms pet sold only once per event.
     *
     * @param message the confirmation message
     */
    void processOrderConfirmed(OrderConfirmedMessage message);
}
