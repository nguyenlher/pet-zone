package com.petstore.orderservice.domain.service.impl;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.petstore.orderservice.domain.model.enums.OutboxStatus;
import com.petstore.orderservice.domain.service.OrderOutboxService;
import com.petstore.orderservice.infra.entity.OutboxEventEntity;
import com.petstore.orderservice.infra.repository.jpa.JpaOutboxEventRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderOutboxServiceImpl implements OrderOutboxService {

    private final JpaOutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public UUID recordEvent(String aggregateType, String aggregateId, String eventType, String topic, Object payload, String traceId) {
        String jsonPayload;
        try {
            jsonPayload = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize outbox event payload for order aggregate: {}", aggregateId, e);
            throw new IllegalArgumentException("Cannot serialize outbox payload to JSON", e);
        }

        OutboxEventEntity entity = OutboxEventEntity.builder()
                .aggregateType(aggregateType)
                .aggregateId(aggregateId)
                .eventType(eventType)
                .topic(topic)
                .payload(jsonPayload)
                .traceId(traceId)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .maxRetries(5)
                .nextRetryAt(Instant.now())
                .createdAt(Instant.now())
                .build();

        OutboxEventEntity saved = outboxEventRepository.save(entity);
        log.info("Recorded order outbox event: id={}, type={}, aggregateId={}", saved.getId(), eventType, aggregateId);
        return saved.getId();
    }

    @Override
    @Transactional
    public void replayFailedEvent(UUID eventId, String adminUser) {
        OutboxEventEntity event = outboxEventRepository.findById(eventId)
                .orElseThrow(() -> new IllegalArgumentException("Outbox event not found: " + eventId));

        if (event.getStatus() != OutboxStatus.FAILED) {
            throw new IllegalStateException("Only FAILED outbox events can be replayed. Current status: " + event.getStatus());
        }

        event.setStatus(OutboxStatus.PENDING);
        event.setRetryCount(0);
        event.setNextRetryAt(Instant.now());
        event.setLastError(null);
        outboxEventRepository.save(event);

        log.warn("[AUDIT] Admin user: {} replayed order outbox event {} at {}", adminUser, eventId, Instant.now());
    }
}
