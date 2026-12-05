package com.petstore.paymentservice.infra.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;

@Entity
@Table(name = "payment_attempts")
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PaymentAttemptEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    UUID id;

    @Column(name = "payment_id", nullable = false)
    UUID paymentId;

    @Column(name = "attempt_number", nullable = false)
    int attemptNumber;

    @Column(name = "gateway_code", length = 50, nullable = false)
    String gatewayCode;

    @Column(name = "gateway_transaction_id", length = 100)
    String gatewayTransactionId;

    @Column(name = "payment_url", columnDefinition = "TEXT")
    String paymentUrl;

    @Column(name = "status", length = 30, nullable = false)
    String status;

    @Column(name = "expired_at")
    LocalDateTime expiredAt;

    @Column(name = "created_at")
    LocalDateTime createdAt;
}

