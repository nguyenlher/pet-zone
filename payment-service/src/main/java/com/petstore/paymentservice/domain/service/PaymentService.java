package com.petstore.paymentservice.domain.service;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.petstore.paymentservice.api.dto.response.PaymentCallbackResponse;
import com.petstore.paymentservice.domain.model.Payment;
import com.petstore.paymentservice.domain.model.enums.PaymentMethod;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;

public interface PaymentService {

    record PaymentResult(UUID id, UUID orderId, String paymentUrl, PaymentStatus status) {}

    PaymentResult createPayment(UUID orderId, PaymentMethod method, String ipAddress);

    PaymentCallbackResponse handleReturn(String gatewayCode, Map<String, String> queryParams);

    Optional<Payment> getPaymentByOrderId(UUID orderId);
}
