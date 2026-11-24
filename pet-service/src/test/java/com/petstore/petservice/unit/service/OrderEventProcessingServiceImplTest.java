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
import org.springframework.test.util.ReflectionTestUtils;

import com.petstore.petservice.domain.repository.ProcessedEventRepository;
import com.petstore.petservice.domain.repository.ReservationRepository;
import com.petstore.petservice.domain.service.OrderEventProcessingService.OrderCancelledCommand;
import com.petstore.petservice.domain.service.OrderEventProcessingService.OrderConfirmedCommand;
import com.petstore.petservice.domain.service.OrderEventProcessingService.OrderItemCommand;
import com.petstore.petservice.domain.service.PetReservationService;
import com.petstore.petservice.domain.service.StockReservationService;
import com.petstore.petservice.domain.service.impl.OrderEventProcessingServiceImpl;

@ExtendWith(MockitoExtension.class)
class OrderEventProcessingServiceImplTest {

    @Mock
    private StockReservationService stockReservationService;

    @Mock
    private PetReservationService petReservationService;

    @Mock
    private ProcessedEventRepository processedEventRepository;

    @Mock
    private ReservationRepository reservationRepository;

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

        OrderCancelledCommand command = new OrderCancelledCommand(
                orderId,
                eventId,
                List.of(
                        new OrderItemCommand("PRODUCT", productId, 2),
                        new OrderItemCommand("PET", petId, 1)
                )
        );

        when(processedEventRepository.existsByEventIdAndConsumerName(eq(eventId), any())).thenReturn(false);

        processingService.processOrderCancelled(command);

        verify(stockReservationService).restoreStock(productId, 2);
        verify(petReservationService).restorePet(petId);
        verify(processedEventRepository).saveProcessedEvent(eq(eventId), eq("pet-service-group"), eq("order.cancelled"), eq(orderId.toString()));
    }

    @Test
    @DisplayName("Should skip processing order cancelled when event was already processed")
    void processOrderCancelled_duplicateEvent_skips() {
        UUID eventId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();

        OrderCancelledCommand command = new OrderCancelledCommand(
                orderId,
                eventId,
                List.of(
                        new OrderItemCommand("PRODUCT", productId, 2)
                )
        );

        when(processedEventRepository.existsByEventIdAndConsumerName(eq(eventId), any())).thenReturn(true);

        processingService.processOrderCancelled(command);

        verify(stockReservationService, never()).restoreStock(any(), any());
        verify(petReservationService, never()).restorePet(any());
        verify(processedEventRepository, never()).saveProcessedEvent(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Should process order confirmed and confirm pet sold when event is new")
    void processOrderConfirmed_newEvent_confirmsPetSold() {
        UUID eventId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();

        OrderConfirmedCommand command = new OrderConfirmedCommand(
                orderId,
                eventId,
                List.of(
                        new OrderItemCommand("PET", petId, 1)
                )
        );

        when(processedEventRepository.existsByEventIdAndConsumerName(eq(eventId), any())).thenReturn(false);

        processingService.processOrderConfirmed(command);

        verify(petReservationService).confirmPetSold(petId);
        verify(processedEventRepository).saveProcessedEvent(eq(eventId), eq("pet-service-group"), eq("order.confirmed"), eq(orderId.toString()));
    }
}
