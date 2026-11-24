package com.petstore.statisticsservice.infra.client.impl;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.petstore.statisticsservice.domain.client.PaymentClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentClientImpl implements PaymentClient {

    @Qualifier("paymentRestClient")
    private final RestClient paymentRestClient;

    @Value("${api.key:${api-key.value:default-secret-key}}")
    private String apiKey;

    @Override
    public PaymentStatisticDTO getPaymentStatistics(LocalDate startDate, LocalDate endDate) {
        log.info("Calling payment-service private API for statistics");

        try {
            return paymentRestClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/private/payments/statistics")
                            .queryParamIfPresent("startDate", Optional.ofNullable(startDate))
                            .queryParamIfPresent("endDate", Optional.ofNullable(endDate))
                            .build())
                    .header("X-API-KEY", apiKey)
                    .retrieve()
                    .body(PaymentStatisticDTO.class);
        } catch (Exception e) {
            log.error("Error calling payment-service: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to get payment statistics", e);
        }
    }
}
