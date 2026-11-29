package com.petstore.orderservice.domain.client;

import java.util.Optional;
import java.util.UUID;

import com.petstore.orderservice.api.dto.response.PaymentResponse;
import com.petstore.orderservice.api.dto.response.PaymentStatusResponse;

public interface PaymentClient {
    PaymentResponse createPayment(UUID orderId, String paymentMethod);
    Optional<PaymentStatusResponse> getPaymentStatus(UUID orderId);
}
