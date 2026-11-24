package com.petstore.paymentservice.domain.model.command;

import java.math.BigDecimal;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;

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
public class PaymentQueryResult {
    private String transactionId;
    private String gatewayTransactionId;
    private PaymentStatus status;
    private BigDecimal amount;
    private String rawMessage;
}

