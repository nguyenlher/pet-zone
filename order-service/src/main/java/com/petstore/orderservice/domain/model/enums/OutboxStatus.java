package com.petstore.orderservice.domain.model.enums;

public enum OutboxStatus {
    PENDING,
    RETRYING,
    PUBLISHED,
    FAILED
}
