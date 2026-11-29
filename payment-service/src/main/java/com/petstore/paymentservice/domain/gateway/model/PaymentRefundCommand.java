package com.petstore.paymentservice.domain.gateway.model;

import java.math.BigDecimal;
import java.util.UUID;

import lombok.Builder;

@Builder
public record PaymentRefundCommand(
        UUID paymentId,
        String idempotencyKey,
        BigDecimal refundAmount,
        String currency,
        String reason,
        String refundChannel,
        String bankReferenceNo,
        String requestedBy
) {}
