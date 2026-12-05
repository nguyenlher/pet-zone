package com.petstore.petservice.infra.repository.impl;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.petstore.petservice.domain.model.Reservation;
import com.petstore.petservice.domain.model.enums.ReservationStatus;
import com.petstore.petservice.domain.repository.ReservationRepository;
import com.petstore.petservice.infra.mapper.ReservationMapper;
import com.petstore.petservice.infra.repository.jpa.JpaReservationRepository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class ReservationRepositoryImpl implements ReservationRepository {

    private final JpaReservationRepository jpaReservationRepository;
    private final ReservationMapper reservationMapper;

    @Override
    public Reservation save(Reservation reservation) {
        var entity = reservationMapper.toEntity(reservation);
        var savedEntity = jpaReservationRepository.save(entity);
        return reservationMapper.toDomain(savedEntity);
    }

    @Override
    public Optional<Reservation> findById(UUID id) {
        return jpaReservationRepository.findById(id).map(reservationMapper::toDomain);
    }

    @Override
    public Optional<Reservation> findByOrderIdAndItemTypeAndItemId(UUID orderId, String itemType, UUID itemId) {
        return jpaReservationRepository.findByOrderIdAndItemTypeAndItemId(orderId, itemType, itemId)
                .map(reservationMapper::toDomain);
    }

    @Override
    public List<Reservation> findByOrderId(UUID orderId) {
        return reservationMapper.toDomainList(jpaReservationRepository.findByOrderId(orderId));
    }

    @Override
    public List<Reservation> findByStatusAndExpiredAtBefore(ReservationStatus status, Instant now) {
        return reservationMapper.toDomainList(jpaReservationRepository.findByStatusAndExpiredAtBefore(status, now));
    }

    @Override
    public void deleteById(UUID id) {
        jpaReservationRepository.deleteById(id);
    }
}
