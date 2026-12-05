package com.petstore.statisticsservice.infra.client.impl;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.petstore.statisticsservice.domain.client.OrderClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class OrderClientImpl implements OrderClient {

    @Qualifier("orderRestClient")
    private final RestClient orderRestClient;

    @Value("${api.key:${api-key.value:default-secret-key}}")
    private String apiKey;

    @Override
    public OrderStatisticDTO getOrderStatistics(LocalDate startDate, LocalDate endDate, Integer topPetsLimit) {
        log.info("Calling order-service private API for statistics");

        try {
            return orderRestClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/private/orders/statistics")
                            .queryParamIfPresent("startDate", Optional.ofNullable(startDate))
                            .queryParamIfPresent("endDate", Optional.ofNullable(endDate))
                            .queryParamIfPresent("topPetsLimit", Optional.ofNullable(topPetsLimit))
                            .build())
                    .header("X-API-KEY", apiKey)
                    .retrieve()
                    .body(OrderStatisticDTO.class);
        } catch (Exception e) {
            log.error("Error calling order-service: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to get order statistics", e);
        }
    }
}
