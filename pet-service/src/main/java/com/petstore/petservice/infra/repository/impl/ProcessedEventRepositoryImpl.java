package com.petstore.petservice.infra.repository.impl;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.petstore.petservice.domain.repository.ProcessedEventRepository;
import com.petstore.petservice.infra.entity.ProcessedEventEntity;
import com.petstore.petservice.infra.repository.jpa.JpaProcessedEventRepository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class ProcessedEventRepositoryImpl implements ProcessedEventRepository {

    private final JpaProcessedEventRepository jpaProcessedEventRepository;

    @Override
    public boolean existsByEventIdAndConsumerName(UUID eventId, String consumerName) {
        return jpaProcessedEventRepository.existsByEventIdAndConsumerName(eventId, consumerName);
    }

    @Override
    public void saveProcessedEvent(UUID eventId, String consumerName, String eventType, String aggregateId) {
        ProcessedEventEntity entity = ProcessedEventEntity.builder()
                .eventId(eventId)
                .consumerName(consumerName)
                .eventType(eventType)
                .aggregateId(aggregateId)
                .processedAt(Instant.now())
                .build();
        jpaProcessedEventRepository.save(entity);
    }
}
