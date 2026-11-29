package com.petstore.paymentservice.domain.client;

import java.util.UUID;

public interface OrderClient {

    record OrderInfo(UUID orderId, UUID userId, double totalAmount) {}

    OrderInfo getOrder(UUID orderId);
}
