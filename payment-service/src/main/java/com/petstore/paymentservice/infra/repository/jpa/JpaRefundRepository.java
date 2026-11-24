package com.petstore.paymentservice.infra.repository.jpa;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.petstore.paymentservice.infra.entity.RefundEntity;

@Repository
public interface JpaRefundRepository extends JpaRepository<RefundEntity, UUID> {
    Optional<RefundEntity> findByIdempotencyKey(String idempotencyKey);
    List<RefundEntity> findByPaymentId(UUID paymentId);
}

