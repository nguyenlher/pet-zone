package com.petstore.statisticsservice.infra.client.impl;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.petstore.statisticsservice.domain.client.PetClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class PetClientImpl implements PetClient {

    @Qualifier("petRestClient")
    private final RestClient petRestClient;

    @Value("${api.key:${api-key.value:default-secret-key}}")
    private String apiKey;

    @Override
    public PetStatisticDTO getPetStatistics(Integer topPetsLimit) {
        log.info("Calling pet-service private API for statistics");

        try {
            return petRestClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/private/pets/statistics")
                            .queryParamIfPresent("topPetsLimit", Optional.ofNullable(topPetsLimit))
                            .build())
                    .header("X-API-KEY", apiKey)
                    .retrieve()
                    .body(PetStatisticDTO.class);
        } catch (Exception e) {
            log.error("Error calling pet-service: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to get pet statistics", e);
        }
    }
}
