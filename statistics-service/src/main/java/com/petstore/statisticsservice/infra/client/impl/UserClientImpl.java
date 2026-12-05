package com.petstore.statisticsservice.infra.client.impl;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.petstore.statisticsservice.domain.client.UserClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class UserClientImpl implements UserClient {

    @Qualifier("userRestClient")
    private final RestClient userRestClient;

    @Value("${api.key:${api-key.value:default-secret-key}}")
    private String apiKey;

    @Override
    public UserStatisticDTO getUserStatistics(LocalDate startDate, LocalDate endDate) {
        log.info("Calling user-service private API for statistics");

        try {
            return userRestClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/private/users/statistics")
                            .queryParamIfPresent("startDate", Optional.ofNullable(startDate))
                            .queryParamIfPresent("endDate", Optional.ofNullable(endDate))
                            .build())
                    .header("X-API-KEY", apiKey)
                    .retrieve()
                    .body(UserStatisticDTO.class);
        } catch (Exception e) {
            log.error("Error calling user-service: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to get user statistics", e);
        }
    }
}
