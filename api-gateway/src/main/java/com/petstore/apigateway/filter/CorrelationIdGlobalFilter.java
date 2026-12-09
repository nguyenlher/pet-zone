package com.petstore.apigateway.filter;

import java.util.UUID;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

/**
 * Ensures every request entering the system has an {@code X-Correlation-Id}.
 * If the client already provides one it is reused, otherwise a UUID is created.
 * The same value is forwarded to downstream services and returned to the client.
 */
@Component
public class CorrelationIdGlobalFilter implements GlobalFilter, Ordered {

    public static final String HEADER_NAME = "X-Correlation-Id";
    private static final int MAX_LENGTH = 128;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String correlationId = normalize(exchange.getRequest().getHeaders().getFirst(HEADER_NAME));

        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> headers.set(HEADER_NAME, correlationId))
                .build();

        // Set once, right before the response is committed. Downstream services also
        // return the header, and Spring Cloud Gateway copies those headers; using
        // beforeCommit + set() avoids duplicate X-Correlation-Id lines in the response.
        exchange.getResponse().beforeCommit(() -> {
            exchange.getResponse().getHeaders().set(HEADER_NAME, correlationId);
            return Mono.empty();
        });

        return chain.filter(exchange.mutate().request(request).build());
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    private String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return UUID.randomUUID().toString();
        }

        String value = raw.trim();
        if (value.length() > MAX_LENGTH) {
            value = value.substring(0, MAX_LENGTH);
        }

        value = value.replaceAll("[^A-Za-z0-9._-]", "");
        return value.isEmpty() ? UUID.randomUUID().toString() : value;
    }
}
