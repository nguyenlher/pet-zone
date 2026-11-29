package com.petstore.paymentservice.api.dto.request;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RefundRequest {
    private String idempotencyKey;
    private BigDecimal refundAmount;
    private String currency = "VND";
    private String reason;
    private String refundChannel = "GATEWAY_API";
    private String bankReferenceNo;
    private String requestedBy;
}
