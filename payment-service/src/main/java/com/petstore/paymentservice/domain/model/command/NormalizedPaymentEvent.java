package com.petstore.paymentservice.domain.model.command;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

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
public class NormalizedPaymentEvent {
    private String gatewayCode;
    private String eventId;           // Định danh duy nhất của event phía Gateway
    private String eventType;         // "PAYMENT_SUCCESS", "PAYMENT_FAILED", "REFUND_SUCCESS"
    private UUID orderId;             // Có thể null nếu sai cú pháp
    private String transactionId;     // Mã tham chiếu đối soát
    private BigDecimal amount;        // Số tiền thực nhận
    @Builder.Default
    private String currency = "VND";
    private PaymentStatus status;     // SUCCESS, FAILED, PENDING
    private String rawMessage;
    private Map<String, Object> metadata;
}

