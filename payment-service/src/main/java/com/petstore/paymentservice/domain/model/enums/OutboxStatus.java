package com.petstore.paymentservice.domain.model.enums;

public enum OutboxStatus {
    PENDING,
    RETRYING,
    PUBLISHED,
    FAILED
}
