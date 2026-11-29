package com.petstore.paymentservice.domain.gateway.model;

import com.petstore.paymentservice.domain.model.enums.PaymentStatus;

import lombok.Builder;

@Builder
public record PaymentInitResult(
        String transactionId,
        String paymentUrl,
        String displayType,
        PaymentStatus status
) {}
