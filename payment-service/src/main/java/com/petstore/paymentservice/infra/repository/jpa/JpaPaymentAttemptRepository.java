package com.petstore.paymentservice.infra.repository.jpa;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.petstore.paymentservice.infra.entity.PaymentAttemptEntity;

@Repository
public interface JpaPaymentAttemptRepository extends JpaRepository<PaymentAttemptEntity, UUID> {
    List<PaymentAttemptEntity> findByPaymentIdOrderByAttemptNumberAsc(UUID paymentId);
    Optional<PaymentAttemptEntity> findByGatewayCodeAndGatewayTransactionId(String gatewayCode, String gatewayTransactionId);
}

