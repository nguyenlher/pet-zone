package com.petstore.petservice.infra.repository.jpa;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.petstore.petservice.domain.model.enums.ReservationStatus;
import com.petstore.petservice.infra.entity.ReservationEntity;

@Repository
public interface JpaReservationRepository extends JpaRepository<ReservationEntity, UUID> {

    Optional<ReservationEntity> findByOrderIdAndItemTypeAndItemId(UUID orderId, String itemType, UUID itemId);

    List<ReservationEntity> findByOrderId(UUID orderId);

    List<ReservationEntity> findByStatusAndExpiredAtBefore(ReservationStatus status, Instant now);
}
