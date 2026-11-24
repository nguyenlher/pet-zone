package com.petstore.paymentservice.domain.model.command;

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
public class PaymentInitResult {
    private UUID paymentId;
    private UUID attemptId;
    private String transactionId;
    private String paymentUrl;        // Link redirect hoặc URL ảnh VietQR
    private String displayType;       // "REDIRECT_URL", "EMBEDDED_QR", "NONE"
    private PaymentStatus status;
}

