package com.petstore.paymentservice.domain.model.command;

import java.math.BigDecimal;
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
public class PaymentRefundCommand {
    private UUID paymentId;
    private String idempotencyKey;
    private BigDecimal refundAmount;
    @Builder.Default
    private String currency = "VND";
    private String reason;
    @Builder.Default
    private String refundChannel = "GATEWAY_API"; // "GATEWAY_API" hoặc "MANUAL"
    private String bankReferenceNo;
    private String requestedBy;
}

