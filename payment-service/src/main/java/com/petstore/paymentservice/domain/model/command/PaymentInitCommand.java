package com.petstore.paymentservice.domain.model.command;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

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
public class PaymentInitCommand {
    private UUID orderId;
    private UUID userId;
    private String gatewayCode;       // "vnpay", "sepay", "momo"
    private BigDecimal amount;        // Chuẩn BigDecimal
    @Builder.Default
    private String currency = "VND";  // "VND", "USD"
    private String description;
    private String clientIp;          // Cho VNPay
    private String returnUrl;         // Redirect URL sau khi hoàn tất
    private String cancelUrl;
    private Map<String, Object> metadata;
}

