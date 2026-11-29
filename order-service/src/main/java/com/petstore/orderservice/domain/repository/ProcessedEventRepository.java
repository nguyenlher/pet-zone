package com.petstore.orderservice.domain.repository;

import java.util.UUID;

public interface ProcessedEventRepository {
    boolean existsByEventIdAndConsumerName(UUID eventId, String consumerName);
    void saveProcessedEvent(UUID eventId, String consumerName, String eventType, String aggregateId);
}
