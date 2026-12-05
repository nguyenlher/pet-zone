package com.petstore.petservice.domain.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.petstore.petservice.domain.model.Reservation;
import com.petstore.petservice.domain.model.enums.ReservationStatus;

public interface ReservationRepository {
    Reservation save(Reservation reservation);
    Optional<Reservation> findById(UUID id);
    Optional<Reservation> findByOrderIdAndItemTypeAndItemId(UUID orderId, String itemType, UUID itemId);
    List<Reservation> findByOrderId(UUID orderId);
    List<Reservation> findByStatusAndExpiredAtBefore(ReservationStatus status, Instant now);
    void deleteById(UUID id);
}
