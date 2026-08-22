package com.petstore.orderservice.domain.service;

import java.util.UUID;

public interface OrderOutboxService {

    /**
     * Record a new event into outbox_events table within the caller's active database transaction.
     *
     * @param aggregateType e.g., "ORDER"
     * @param aggregateId   the orderId (used as Kafka partition key)
     * @param eventType     e.g., "order.created", "order.confirmed", "order.cancelled"
     * @param topic         target Kafka topic
     * @param payload       event payload object
     * @param traceId       distributed trace ID
     * @return the recorded outbox event ID
     */
    UUID recordEvent(String aggregateType, String aggregateId, String eventType, String topic, Object payload, String traceId);

    /**
     * Manually replay a FAILED outbox event (Admin action with audit log).
     *
     * @param eventId   the outbox event ID to replay
     * @param adminUser the admin username or ID performing the action
     */
    void replayFailedEvent(UUID eventId, String adminUser);
}
