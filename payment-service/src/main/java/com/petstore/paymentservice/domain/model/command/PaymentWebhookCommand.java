package com.petstore.paymentservice.domain.model.command;

import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentWebhookCommand {
    private String gatewayCode;
    private String httpMethod;        // "POST" hoặc "GET"
    private String rawPayload;        // Bắt buộc cho HMAC SHA256 / Webhook
    private Map<String, String> queryParams;
    private Map<String, String> headers;
}

