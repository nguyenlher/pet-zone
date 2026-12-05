package com.petstore.paymentservice.domain.gateway.model;

import java.math.BigDecimal;
import java.util.Map;

import com.petstore.paymentservice.domain.model.enums.PaymentStatus;

import lombok.Builder;

@Builder
public record NormalizedPaymentEvent(
        String gatewayCode,
        String eventId,
        String eventType,
        String transactionId,
        BigDecimal amount,
        String currency,
        PaymentStatus status,
        String rawMessage,
        Map<String, Object> metadata
) {}
