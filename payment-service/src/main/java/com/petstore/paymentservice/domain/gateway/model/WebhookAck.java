package com.petstore.paymentservice.domain.gateway.model;

import lombok.Builder;

@Builder
public record WebhookAck(
        int httpStatus,
        Object responseBody,
        String contentType
) {}
