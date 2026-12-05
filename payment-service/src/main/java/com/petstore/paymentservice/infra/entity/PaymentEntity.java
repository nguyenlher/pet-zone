package com.petstore.paymentservice.infra.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import com.petstore.paymentservice.domain.model.enums.PaymentMethod;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;

@Entity
@Table(name = "payments")
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PaymentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    UUID id;

    @Column(name = "order_id", nullable = false)
    UUID orderId;

    @Column(name = "user_id")
    UUID userId;

    @Column(name = "transaction_id", unique = true)
    String transactionId;

    @Column(name = "amount", nullable = false)
    BigDecimal amount;

    @Column(name = "currency", length = 10, nullable = false)
    @Builder.Default
    String currency = "VND";

    @Column(name = "total_refunded_amount", nullable = false)
    @Builder.Default
    BigDecimal totalRefundedAmount = BigDecimal.ZERO;

    @Column(name = "accumulated_paid_amount", nullable = false)
    @Builder.Default
    BigDecimal accumulatedPaidAmount = BigDecimal.ZERO;

    @Column(name = "overpaid_amount", nullable = false)
    @Builder.Default
    BigDecimal overpaidAmount = BigDecimal.ZERO;

    @Column(name = "payment_type", length = 30)
    String paymentType;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false)
    PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    PaymentStatus status;

    @Version
    @Column(name = "version")
    Integer version;

    @Column(name = "expired_at")
    LocalDateTime expiredAt;

    @Column(name = "created_at")
    LocalDateTime createdAt;

    @Column(name = "updated_at")
    LocalDateTime updatedAt;
}
