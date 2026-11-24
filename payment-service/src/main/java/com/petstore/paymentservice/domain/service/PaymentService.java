package com.petstore.paymentservice.domain.service;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.petstore.paymentservice.domain.model.Payment;
import com.petstore.paymentservice.domain.model.enums.PaymentMethod;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;

public interface PaymentService {

    record PaymentResult(UUID id, UUID orderId, String paymentUrl, PaymentStatus status) {}

    record CallbackResult(String code, String message, String transactionId, String status, Boolean success, UUID orderId) {}

    PaymentResult createPayment(UUID orderId, PaymentMethod method, String ipAddress);

    CallbackResult handleCallback(PaymentMethod method, Map<String, String> params);

    CallbackResult handleIpn(PaymentMethod method, Map<String, String> params);

    Optional<Payment> getPaymentByOrderId(UUID orderId);
}
