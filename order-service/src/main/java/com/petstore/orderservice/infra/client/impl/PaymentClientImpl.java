package com.petstore.orderservice.infra.client.impl;

import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import com.petstore.orderservice.api.dto.request.CreatePaymentRequest;
import com.petstore.orderservice.api.dto.response.PaymentResponse;
import com.petstore.orderservice.api.dto.response.PaymentStatusResponse;
import com.petstore.orderservice.domain.client.PaymentClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentClientImpl implements PaymentClient {

    @Qualifier("paymentRestClient")
    private final RestClient paymentRestClient;
    
    @Value("${api.key:HmYCvFBJKWzhJlVH498UjNAdCKC8vwhp}")
    private String apiKey;

    @Override
    public PaymentResponse createPayment(UUID orderId, String paymentMethod) {
        try {
            CreatePaymentRequest request = CreatePaymentRequest.builder()
                    .orderId(orderId)
                    .paymentMethod(paymentMethod)
                    .build();

            return paymentRestClient.post()
                    .uri("/private/payments")
                    .header("X-API-KEY", apiKey)
                    .body(request)
                    .retrieve()
                    .body(PaymentResponse.class);
        } catch (Exception e) {
            log.error("Failed to create payment for order: {}", orderId, e);
            throw new RuntimeException("Failed to create payment: " + e.getMessage());
        }
    }

    @Override
    public Optional<PaymentStatusResponse> getPaymentStatus(UUID orderId) {
        try {
            PaymentStatusResponse response = paymentRestClient.get()
                    .uri("/private/payments/orders/{orderId}/status", orderId)
                    .header("X-API-KEY", apiKey)
                    .retrieve()
                    .body(PaymentStatusResponse.class);
            return Optional.ofNullable(response);
        } catch (HttpClientErrorException.NotFound e) {
            log.info("No payment record found for order: {}", orderId);
            return Optional.empty();
        } catch (Exception e) {
            log.error("Failed to query payment status from payment-service for order: {}", orderId, e);
            throw e;
        }
    }
}
