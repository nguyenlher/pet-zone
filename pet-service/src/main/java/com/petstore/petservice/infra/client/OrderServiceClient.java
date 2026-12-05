package com.petstore.petservice.infra.client;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class OrderServiceClient {

    private final RestClient restClient;
    private final String apiKey;

    public OrderServiceClient(
            @Value("${rest.api.order-service.baseUrl:http://localhost:8084}") String baseUrl,
            @Value("${api.key:test-api-key}") String apiKey
    ) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.apiKey = apiKey;
    }

    public Optional<String> getOrderStatus(UUID orderId) {
        try {
            Map<String, Object> response = restClient.get()
                    .uri("/private/orders/{id}/status", orderId)
                    .header("X-API-KEY", apiKey)
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {});
            if (response != null && response.containsKey("status")) {
                return Optional.ofNullable((String) response.get("status"));
            }
            return Optional.empty();
        } catch (HttpClientErrorException.NotFound e) {
            log.info("Order {} not found in order-service (never persisted or rolled back)", orderId);
            return Optional.of("NOT_FOUND");
        } catch (Exception e) {
            log.error("Failed to query order status for order {} from order-service", orderId, e);
            throw e;
        }
    }
}
