package com.petstore.paymentservice.infra.entity;

import java.math.BigDecimal;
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
@Table(name = "refunds")
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class RefundEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    UUID id;

    @Column(name = "payment_id", nullable = false)
    UUID paymentId;

    @Column(name = "idempotency_key", length = 100, nullable = false, unique = true)
    String idempotencyKey;

    @Column(name = "refund_amount", nullable = false)
    BigDecimal refundAmount;

    @Column(name = "currency", length = 10, nullable = false)
    @Builder.Default
    String currency = "VND";

    @Column(name = "refund_channel", length = 30, nullable = false)
    @Builder.Default
    String refundChannel = "GATEWAY_API";

    @Column(name = "gateway_refund_id", length = 100)
    String gatewayRefundId;

    @Column(name = "status", length = 30, nullable = false)
    String status;

    @Column(name = "reason", columnDefinition = "TEXT")
    String reason;

    @Column(name = "requested_by", length = 100)
    String requestedBy;

    @Column(name = "created_at")
    LocalDateTime createdAt;

    @Column(name = "updated_at")
    LocalDateTime updatedAt;
}

