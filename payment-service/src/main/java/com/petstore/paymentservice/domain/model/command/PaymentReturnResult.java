package com.petstore.paymentservice.domain.model.command;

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
public class PaymentReturnResult {
    private boolean signatureValid;
    private String transactionId;
    private UUID orderId;
    private String responseCode;
    private String message;
}

