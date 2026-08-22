package com.petstore.petservice.infra.worker;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.petstore.petservice.domain.model.enums.ReservationStatus;
import com.petstore.petservice.domain.service.PetReservationService;
import com.petstore.petservice.domain.service.StockReservationService;
import com.petstore.petservice.infra.client.OrderServiceClient;
import com.petstore.petservice.infra.entity.ReservationEntity;
import com.petstore.petservice.infra.repository.jpa.JpaReservationRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class OrphanedReservationReconciliationJob {

    private final JpaReservationRepository reservationRepository;
    private final StockReservationService stockReservationService;
    private final PetReservationService petReservationService;
    private final OrderServiceClient orderServiceClient;

    /**
     * Runs periodically to reconcile expired reservations that were never confirmed or cancelled via Kafka events.
     */
    @Scheduled(fixedDelayString = "${app.reservation.reconciliation-delay:600000}")
    @Transactional
    public void reconcileOrphanedReservations() {
        Instant now = Instant.now();
        List<ReservationEntity> expiredReservations = reservationRepository
                .findByStatusAndExpiredAtBefore(ReservationStatus.RESERVED, now);

        if (expiredReservations.isEmpty()) {
            return;
        }

        log.info("Found {} expired reservations to reconcile", expiredReservations.size());

        for (ReservationEntity reservation : expiredReservations) {
            try {
                Optional<String> orderStatusOpt = orderServiceClient.getOrderStatus(reservation.getOrderId());
                if (orderStatusOpt.isPresent()) {
                    String status = orderStatusOpt.get();
                    if ("NOT_FOUND".equalsIgnoreCase(status) || "CANCELLED".equalsIgnoreCase(status) || "PAYMENT_FAILED".equalsIgnoreCase(status)) {
                        log.warn("Reconciling orphaned reservation {} (orderId: {}, status: {}): releasing stock/pet",
                                reservation.getId(), reservation.getOrderId(), status);
                        releaseReservation(reservation);
                    } else if ("CONFIRM".equalsIgnoreCase(status) || "SHIPPED".equalsIgnoreCase(status) || "DELIVERED".equalsIgnoreCase(status)) {
                        log.info("Order {} was confirmed. Marking reservation {} as CONFIRMED",
                                reservation.getOrderId(), reservation.getId());
                        reservation.setStatus(ReservationStatus.CONFIRMED);
                        reservationRepository.save(reservation);
                    }
                }
            } catch (Exception e) {
                log.warn("Failed to reconcile reservation {} due to order-service communication error. Will retry in next run.",
                        reservation.getId(), e);
            }
        }
    }

    private void releaseReservation(ReservationEntity reservation) {
        if ("PRODUCT".equalsIgnoreCase(reservation.getItemType())) {
            stockReservationService.restoreStock(reservation.getItemId(), reservation.getQuantity());
        } else if ("PET".equalsIgnoreCase(reservation.getItemType())) {
            petReservationService.restorePet(reservation.getItemId());
        }
        reservation.setStatus(ReservationStatus.RELEASED);
        reservationRepository.save(reservation);
    }
}
