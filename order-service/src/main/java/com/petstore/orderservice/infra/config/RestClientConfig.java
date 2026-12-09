package com.petstore.orderservice.infra.config;

import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import com.petstore.orderservice.infra.config.observability.CorrelationIdFilter;

@Configuration
public class RestClientConfig {
    @Value("${rest.api.user-service.baseUrl}")
    private String userServiceBaseUrl;

    @Value("${rest.api.pet-service.baseUrl}")
    private String petServiceBaseUrl;

    @Value("${rest.api.payment-service.baseUrl}")
    private String paymentServiceBaseUrl;

    @Value("${api.key:HmYCvFBJKWzhJlVH498UjNAdCKC8vwhp}")
    private String apiKey;

    @Bean
    public RestClient userRestClient() {
        return buildClient(userServiceBaseUrl);
    }

    @Bean
    public RestClient petRestClient() {
        return buildClient(petServiceBaseUrl);
    }

    @Bean
    public RestClient paymentRestClient() {
        return buildClient(paymentServiceBaseUrl);
    }

    /**
     * Builds a RestClient that forwards the incoming correlation id to downstream
     * services, so logs from order-service and pet-service share the same id.
     */
    private RestClient buildClient(String baseUrl) {
        return RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("X-API-KEY", apiKey)
                .requestInterceptor((request, body, execution) -> {
                    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
                    if (correlationId != null && !correlationId.isBlank()) {
                        request.getHeaders().set(CorrelationIdFilter.HEADER_NAME, correlationId);
                    }
                    return execution.execute(request, body);
                })
                .build();
    }
}
