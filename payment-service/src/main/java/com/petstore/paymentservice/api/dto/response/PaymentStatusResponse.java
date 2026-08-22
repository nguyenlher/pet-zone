package com.petstore.paymentservice.api.dto.response;

import java.util.UUID;

import com.petstore.paymentservice.domain.model.enums.PaymentStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentStatusResponse {
    private UUID orderId;
    private PaymentStatus status;
    private String transactionId;
}
