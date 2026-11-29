package com.petstore.paymentservice.domain.gateway.model;

import lombok.Builder;

@Builder
public record PaymentRefundResult(
        boolean success,
        String refundStatus,
        String gatewayRefundId,
        String message
) {}
