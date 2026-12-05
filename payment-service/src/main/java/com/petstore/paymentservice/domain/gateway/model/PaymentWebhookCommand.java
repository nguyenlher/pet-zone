package com.petstore.paymentservice.domain.gateway.model;

import java.util.Map;

import lombok.Builder;

@Builder
public record PaymentWebhookCommand(
        String gatewayCode,
        String httpMethod,
        String rawPayload,
        Map<String, String> queryParams,
        Map<String, String> headers
) {}
