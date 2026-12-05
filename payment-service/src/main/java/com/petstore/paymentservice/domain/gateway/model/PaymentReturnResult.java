package com.petstore.paymentservice.domain.gateway.model;

import java.util.UUID;

import lombok.Builder;

@Builder
public record PaymentReturnResult(
        boolean signatureValid,
        String transactionId,
        UUID orderId,
        String responseCode,
        String message
) {}
