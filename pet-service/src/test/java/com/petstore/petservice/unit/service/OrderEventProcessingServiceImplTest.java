package com.petstore.petservice.unit.service;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.petstore.petservice.api.consumer.message.OrderCancelledMessage;
import com.petstore.petservice.api.consumer.message.OrderConfirmedMessage;
import com.petstore.petservice.api.consumer.message.OrderItemMessage;
import com.petstore.petservice.domain.service.PetReservationService;
import com.petstore.petservice.domain.service.StockReservationService;
import com.petstore.petservice.domain.service.impl.OrderEventProcessingServiceImpl;
import com.petstore.petservice.infra.entity.ProcessedEventEntity;
import com.petstore.petservice.infra.repository.jpa.JpaProcessedEventRepository;

import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class OrderEventProcessingServiceImplTest {

    @Mock
    private StockReservationService stockReservationService;

    @Mock
    private PetReservationService petReservationService;

    @Mock
    private JpaProcessedEventRepository processedEventRepository;

    @Mock
    private com.petstore.petservice.infra.repository.jpa.JpaReservationRepository reservationRepository;

    private OrderEventProcessingServiceImpl processingService;

    @BeforeEach
    void setUp() {

        processingService = new OrderEventProcessingServiceImpl(
                stockReservationService,
                petReservationService,
                processedEventRepository,
                reservationRepository
        );
        ReflectionTestUtils.setField(processingService, "consumerName", "pet-service-group");
        ReflectionTestUtils.setField(processingService, "orderCancelledTopic", "order.cancelled");
        ReflectionTestUtils.setField(processingService, "orderConfirmedTopic", "order.confirmed");
    }


    @Test
    @DisplayName("Should process order cancelled and record processed event when event is new")
    void processOrderCancelled_newEvent_restoresAndRecords() {
        UUID eventId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();

        OrderCancelledMessage message = OrderCancelledMessage.builder()
                .eventId(eventId)
                .orderId(orderId)
                .items(List.of(
                        OrderItemMessage.builder().itemType("PRODUCT").itemId(productId).quantity(2).build(),
                        OrderItemMessage.builder().itemType("PET").itemId(petId).quantity(1).build()
                ))
                .build();

        when(processedEventRepository.existsByEventIdAndConsumerName(eq(eventId), any())).thenReturn(false);

        processingService.processOrderCancelled(message);

        verify(stockReservationService).restoreStock(productId, 2);
        verify(petReservationService).restorePet(petId);
        verify(processedEventRepository).save(any(ProcessedEventEntity.class));
    }

    @Test
    @DisplayName("Should skip processing order cancelled when event was already processed")
    void processOrderCancelled_duplicateEvent_skips() {
        UUID eventId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();

        OrderCancelledMessage message = OrderCancelledMessage.builder()
                .eventId(eventId)
                .orderId(orderId)
                .items(List.of(
                        OrderItemMessage.builder().itemType("PRODUCT").itemId(productId).quantity(2).build()
                ))
                .build();

        when(processedEventRepository.existsByEventIdAndConsumerName(eq(eventId), any())).thenReturn(true);

        processingService.processOrderCancelled(message);

        verify(stockReservationService, never()).restoreStock(any(), any());
        verify(petReservationService, never()).restorePet(any());
        verify(processedEventRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should process order confirmed and confirm pet sold when event is new")
    void processOrderConfirmed_newEvent_confirmsPetSold() {
        UUID eventId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();

        OrderConfirmedMessage message = OrderConfirmedMessage.builder()
                .eventId(eventId)
                .orderId(orderId)
                .items(List.of(
                        OrderItemMessage.builder().itemType("PET").itemId(petId).quantity(1).build()
                ))
                .build();

        when(processedEventRepository.existsByEventIdAndConsumerName(eq(eventId), any())).thenReturn(false);

        processingService.processOrderConfirmed(message);

        verify(petReservationService).confirmPetSold(petId);
        verify(processedEventRepository).save(any(ProcessedEventEntity.class));
    }
}
