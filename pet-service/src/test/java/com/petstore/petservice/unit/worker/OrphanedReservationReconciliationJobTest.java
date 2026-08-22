package com.petstore.petservice.unit.worker;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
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

import com.petstore.petservice.domain.model.enums.ReservationStatus;
import com.petstore.petservice.domain.service.PetReservationService;
import com.petstore.petservice.domain.service.StockReservationService;
import com.petstore.petservice.infra.client.OrderServiceClient;
import com.petstore.petservice.infra.entity.ReservationEntity;
import com.petstore.petservice.infra.repository.jpa.JpaReservationRepository;
import com.petstore.petservice.infra.worker.OrphanedReservationReconciliationJob;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(MockitoExtension.class)
class OrphanedReservationReconciliationJobTest {

    @Mock
    private JpaReservationRepository reservationRepository;

    @Mock
    private StockReservationService stockReservationService;

    @Mock
    private PetReservationService petReservationService;

    @Mock
    private OrderServiceClient orderServiceClient;

    private OrphanedReservationReconciliationJob reconciliationJob;

    @BeforeEach
    void setUp() {
        reconciliationJob = new OrphanedReservationReconciliationJob(
                reservationRepository,
                stockReservationService,
                petReservationService,
                orderServiceClient
        );
    }

    @Test
    @DisplayName("Should release orphaned product reservation when order does not exist (NOT_FOUND)")
    void reconcileOrphanedReservations_orderNotFound_releasesStock() {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        ReservationEntity reservation = ReservationEntity.builder()
                .id(UUID.randomUUID())
                .orderId(orderId)
                .itemType("PRODUCT")
                .itemId(productId)
                .quantity(2)
                .status(ReservationStatus.RESERVED)
                .createdAt(Instant.now().minusSeconds(1800))
                .expiredAt(Instant.now().minusSeconds(600))
                .build();

        when(reservationRepository.findByStatusAndExpiredAtBefore(eq(ReservationStatus.RESERVED), any(Instant.class)))
                .thenReturn(List.of(reservation));
        when(orderServiceClient.getOrderStatus(orderId)).thenReturn(Optional.of("NOT_FOUND"));

        reconciliationJob.reconcileOrphanedReservations();

        verify(stockReservationService).restoreStock(productId, 2);
        assertEquals(ReservationStatus.RELEASED, reservation.getStatus());
        verify(reservationRepository).save(reservation);
    }

    @Test
    @DisplayName("Should release orphaned pet reservation when order is CANCELLED")
    void reconcileOrphanedReservations_orderCancelled_releasesPet() {
        UUID orderId = UUID.randomUUID();
        UUID petId = UUID.randomUUID();
        ReservationEntity reservation = ReservationEntity.builder()
                .id(UUID.randomUUID())
                .orderId(orderId)
                .itemType("PET")
                .itemId(petId)
                .quantity(1)
                .status(ReservationStatus.RESERVED)
                .createdAt(Instant.now().minusSeconds(1800))
                .expiredAt(Instant.now().minusSeconds(600))
                .build();

        when(reservationRepository.findByStatusAndExpiredAtBefore(eq(ReservationStatus.RESERVED), any(Instant.class)))
                .thenReturn(List.of(reservation));
        when(orderServiceClient.getOrderStatus(orderId)).thenReturn(Optional.of("CANCELLED"));

        reconciliationJob.reconcileOrphanedReservations();

        verify(petReservationService).restorePet(petId);
        assertEquals(ReservationStatus.RELEASED, reservation.getStatus());
        verify(reservationRepository).save(reservation);
    }

    @Test
    @DisplayName("Should mark reservation CONFIRMED when order-service confirms order is CONFIRM")
    void reconcileOrphanedReservations_orderConfirmed_marksConfirmed() {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        ReservationEntity reservation = ReservationEntity.builder()
                .id(UUID.randomUUID())
                .orderId(orderId)
                .itemType("PRODUCT")
                .itemId(productId)
                .quantity(1)
                .status(ReservationStatus.RESERVED)
                .createdAt(Instant.now().minusSeconds(1800))
                .expiredAt(Instant.now().minusSeconds(600))
                .build();

        when(reservationRepository.findByStatusAndExpiredAtBefore(eq(ReservationStatus.RESERVED), any(Instant.class)))
                .thenReturn(List.of(reservation));
        when(orderServiceClient.getOrderStatus(orderId)).thenReturn(Optional.of("CONFIRM"));

        reconciliationJob.reconcileOrphanedReservations();

        verify(stockReservationService, never()).restoreStock(any(), any());
        assertEquals(ReservationStatus.CONFIRMED, reservation.getStatus());
        verify(reservationRepository).save(reservation);
    }
}
