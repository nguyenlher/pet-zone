package com.petstore.paymentservice.domain.gateway.model;

import java.math.BigDecimal;
import java.util.UUID;

import lombok.Builder;

@Builder
public record PaymentInitCommand(
        UUID orderId,
        UUID userId,
        String gatewayCode,
        BigDecimal amount,
        String currency,
        String clientIp
) {}
