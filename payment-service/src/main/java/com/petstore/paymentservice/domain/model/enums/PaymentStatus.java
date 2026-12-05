package com.petstore.paymentservice.domain.model.enums;

public enum PaymentStatus {
    PENDING,
    SUCCESS,
    FAILED,
    EXPIRED,
    REFUND_PENDING,
    PARTIALLY_REFUNDED,
    REFUNDED,
    CANCELLED
}
