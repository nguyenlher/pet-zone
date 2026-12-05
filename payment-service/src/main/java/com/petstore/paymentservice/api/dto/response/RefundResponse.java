package com.petstore.paymentservice.api.dto.response;

import lombok.Builder;

@Builder
public record RefundResponse(
        boolean success,
        String refundStatus,
        String gatewayRefundId,
        String message
) {}
