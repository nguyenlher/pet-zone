package com.petstore.paymentservice.domain.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import com.petstore.paymentservice.domain.model.enums.PaymentMethod;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldDefaults;

@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class Payment {
    UUID id;
    UUID orderId;
    UUID userId;
    String transactionId;
    BigDecimal amount;
    @Builder.Default
    String currency = "VND";
    @Builder.Default
    BigDecimal totalRefundedAmount = BigDecimal.ZERO;
    @Builder.Default
    BigDecimal accumulatedPaidAmount = BigDecimal.ZERO;
    @Builder.Default
    BigDecimal overpaidAmount = BigDecimal.ZERO;
    String paymentType;
    PaymentMethod paymentMethod;
    PaymentStatus status;
    Integer version;
    LocalDateTime expiredAt;
    LocalDateTime createdAt;
    LocalDateTime updatedAt;
}
