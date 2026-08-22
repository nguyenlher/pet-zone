package com.petstore.paymentservice.domain.service;

import java.util.UUID;

public interface PaymentOutboxService {

    /**
     * Record a new event into outbox_events table within the caller's active database transaction.
     *
     * @param aggregateType e.g., "PAYMENT"
     * @param aggregateId   the orderId or paymentId (used as Kafka partition key)
     * @param eventType     e.g., "payment.succeeded", "payment.failed"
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
