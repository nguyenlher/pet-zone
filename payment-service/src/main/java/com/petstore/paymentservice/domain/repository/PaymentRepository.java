package com.petstore.paymentservice.domain.repository;

import java.util.Optional;
import java.util.UUID;

import com.petstore.paymentservice.domain.model.Payment;

public interface PaymentRepository {
    Payment save(Payment payment);

    Optional<Payment> findById(UUID id);

    Optional<Payment> findByOrderId(UUID orderId);

    Optional<Payment> findByTransactionId(String transactionId);
}
