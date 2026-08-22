package com.petstore.petservice.domain.service.impl;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petstore.petservice.api.consumer.message.OrderCancelledMessage;
import com.petstore.petservice.api.consumer.message.OrderConfirmedMessage;
import com.petstore.petservice.api.consumer.message.OrderItemMessage;
import com.petstore.petservice.domain.model.enums.ReservationStatus;
import com.petstore.petservice.domain.service.OrderEventProcessingService;
import com.petstore.petservice.domain.service.PetReservationService;
import com.petstore.petservice.domain.service.StockReservationService;
import com.petstore.petservice.infra.entity.ProcessedEventEntity;
import com.petstore.petservice.infra.repository.jpa.JpaProcessedEventRepository;
import com.petstore.petservice.infra.repository.jpa.JpaReservationRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderEventProcessingServiceImpl implements OrderEventProcessingService {

    private final StockReservationService stockReservationService;
    private final PetReservationService petReservationService;
    private final JpaProcessedEventRepository processedEventRepository;
    private final JpaReservationRepository reservationRepository;

    @Value("${spring.kafka.consumer.group-id:pet-service-group}")
    private String consumerName;

    @Value("${app.kafka.topics.order.cancelled:order.cancelled}")
    private String orderCancelledTopic;

    @Value("${app.kafka.topics.order.confirmed:order.confirmed}")
    private String orderConfirmedTopic;

    @Override
    @Transactional
    public void processOrderCancelled(OrderCancelledMessage message) {
        UUID eventId = resolveEventId(message.getEventId(), message.getOrderId(), orderCancelledTopic);

        if (processedEventRepository.existsByEventIdAndConsumerName(eventId, consumerName)) {
            log.warn("Event {} already processed by {}, skipping duplicate order cancelled event for order: {}",
                    eventId, consumerName, message.getOrderId());
            return;
        }

        if (message.getItems() != null) {
            for (OrderItemMessage item : message.getItems()) {
                if ("PRODUCT".equals(item.getItemType())) {
                    log.info("Restoring stock - productId: {}, quantity: {}", item.getItemId(), item.getQuantity());
                    stockReservationService.restoreStock(item.getItemId(), item.getQuantity());
                } else if ("PET".equals(item.getItemType())) {
                    log.info("Restoring pet availability - petId: {}", item.getItemId());
                    petReservationService.restorePet(item.getItemId());
                }
            }
        }

        // Release reservations for this order
        if (message.getOrderId() != null) {
            reservationRepository.findByOrderId(message.getOrderId()).forEach(r -> {
                r.setStatus(ReservationStatus.RELEASED);
                reservationRepository.save(r);
            });
        }

        ProcessedEventEntity processedEvent = ProcessedEventEntity.builder()
                .eventId(eventId)
                .consumerName(consumerName)
                .eventType(orderCancelledTopic)
                .aggregateId(message.getOrderId() != null ? message.getOrderId().toString() : "UNKNOWN")
                .processedAt(Instant.now())
                .build();
        processedEventRepository.save(processedEvent);
        log.info("Successfully processed and recorded idempotent event {} for cancelled order {}", eventId, message.getOrderId());
    }

    @Override
    @Transactional
    public void processOrderConfirmed(OrderConfirmedMessage message) {
        UUID eventId = resolveEventId(message.getEventId(), message.getOrderId(), orderConfirmedTopic);

        if (processedEventRepository.existsByEventIdAndConsumerName(eventId, consumerName)) {
            log.warn("Event {} already processed by {}, skipping duplicate order confirmed event for order: {}",
                    eventId, consumerName, message.getOrderId());
            return;
        }

        if (message.getItems() != null) {
            for (OrderItemMessage item : message.getItems()) {
                if ("PET".equals(item.getItemType())) {
                    log.info("Confirming pet sold - petId: {}", item.getItemId());
                    petReservationService.confirmPetSold(item.getItemId());
                }
            }
        }

        // Confirm reservations for this order
        if (message.getOrderId() != null) {
            reservationRepository.findByOrderId(message.getOrderId()).forEach(r -> {
                r.setStatus(ReservationStatus.CONFIRMED);
                reservationRepository.save(r);
            });
        }

        ProcessedEventEntity processedEvent = ProcessedEventEntity.builder()
                .eventId(eventId)
                .consumerName(consumerName)
                .eventType(orderConfirmedTopic)
                .aggregateId(message.getOrderId() != null ? message.getOrderId().toString() : "UNKNOWN")
                .processedAt(Instant.now())
                .build();
        processedEventRepository.save(processedEvent);
        log.info("Successfully processed and recorded idempotent event {} for confirmed order {}", eventId, message.getOrderId());
    }

    private UUID resolveEventId(UUID eventId, UUID orderId, String eventType) {
        if (eventId != null) {
            return eventId;
        }
        // Fallback deterministic UUID for backward compatibility with legacy messages without eventId
        String source = (orderId != null ? orderId.toString() : "unknown") + ":" + eventType;
        return UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8));
    }
}

