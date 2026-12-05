package com.petstore.petservice.domain.service.impl;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petstore.petservice.domain.model.enums.ReservationStatus;
import com.petstore.petservice.domain.repository.ProcessedEventRepository;
import com.petstore.petservice.domain.repository.ReservationRepository;
import com.petstore.petservice.domain.service.OrderEventProcessingService;
import com.petstore.petservice.domain.service.PetReservationService;
import com.petstore.petservice.domain.service.StockReservationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderEventProcessingServiceImpl implements OrderEventProcessingService {

    private final StockReservationService stockReservationService;
    private final PetReservationService petReservationService;
    private final ProcessedEventRepository processedEventRepository;
    private final ReservationRepository reservationRepository;

    @Value("${spring.kafka.consumer.group-id:pet-service-group}")
    private String consumerName;

    @Value("${app.kafka.topics.order.cancelled:order.cancelled}")
    private String orderCancelledTopic;

    @Value("${app.kafka.topics.order.confirmed:order.confirmed}")
    private String orderConfirmedTopic;

    @Override
    @Transactional
    public void processOrderCancelled(OrderCancelledCommand command) {
        UUID eventId = resolveEventId(command.eventId(), command.orderId(), orderCancelledTopic);

        if (processedEventRepository.existsByEventIdAndConsumerName(eventId, consumerName)) {
            log.warn("Event {} already processed by {}, skipping duplicate order cancelled event for order: {}",
                    eventId, consumerName, command.orderId());
            return;
        }

        if (command.items() != null) {
            for (OrderItemCommand item : command.items()) {
                if ("PRODUCT".equals(item.itemType())) {
                    log.info("Restoring stock - productId: {}, quantity: {}", item.itemId(), item.quantity());
                    stockReservationService.restoreStock(item.itemId(), item.quantity());
                } else if ("PET".equals(item.itemType())) {
                    log.info("Restoring pet availability - petId: {}", item.itemId());
                    petReservationService.restorePet(item.itemId());
                }
            }
        }

        // Release reservations for this order
        if (command.orderId() != null) {
            reservationRepository.findByOrderId(command.orderId()).forEach(r -> {
                r.setStatus(ReservationStatus.RELEASED);
                reservationRepository.save(r);
            });
        }

        processedEventRepository.saveProcessedEvent(
                eventId,
                consumerName,
                orderCancelledTopic,
                command.orderId() != null ? command.orderId().toString() : "UNKNOWN"
        );
        log.info("Successfully processed and recorded idempotent event {} for cancelled order {}", eventId, command.orderId());
    }

    @Override
    @Transactional
    public void processOrderConfirmed(OrderConfirmedCommand command) {
        UUID eventId = resolveEventId(command.eventId(), command.orderId(), orderConfirmedTopic);

        if (processedEventRepository.existsByEventIdAndConsumerName(eventId, consumerName)) {
            log.warn("Event {} already processed by {}, skipping duplicate order confirmed event for order: {}",
                    eventId, consumerName, command.orderId());
            return;
        }

        if (command.items() != null) {
            for (OrderItemCommand item : command.items()) {
                if ("PET".equals(item.itemType())) {
                    log.info("Confirming pet sold - petId: {}", item.itemId());
                    petReservationService.confirmPetSold(item.itemId());
                }
            }
        }

        // Confirm reservations for this order
        if (command.orderId() != null) {
            reservationRepository.findByOrderId(command.orderId()).forEach(r -> {
                r.setStatus(ReservationStatus.CONFIRMED);
                reservationRepository.save(r);
            });
        }

        processedEventRepository.saveProcessedEvent(
                eventId,
                consumerName,
                orderConfirmedTopic,
                command.orderId() != null ? command.orderId().toString() : "UNKNOWN"
        );
        log.info("Successfully processed and recorded idempotent event {} for confirmed order {}", eventId, command.orderId());
    }

    private UUID resolveEventId(UUID explicitEventId, UUID fallbackOrderId, String fallbackTopic) {
        if (explicitEventId != null) {
            return explicitEventId;
        }
        String fallback = fallbackTopic + ":" + (fallbackOrderId != null ? fallbackOrderId : "unknown");
        return UUID.nameUUIDFromBytes(fallback.getBytes(StandardCharsets.UTF_8));
    }
}
