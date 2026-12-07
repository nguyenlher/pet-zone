package com.petstore.apigateway.filter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import reactor.core.publisher.Mono;

class CorrelationIdGlobalFilterTest {

    private final CorrelationIdGlobalFilter filter = new CorrelationIdGlobalFilter();

    @Test
    void reusesClientIdAndForwardsItDownstream() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/public/pets")
                .header(CorrelationIdGlobalFilter.HEADER_NAME, "abc-123")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicReference<String> forwardedValue = new AtomicReference<>();
        Mono<Void> result = filter.filter(exchange, mutatedExchange -> {
            forwardedValue.set(mutatedExchange.getRequest().getHeaders()
                    .getFirst(CorrelationIdGlobalFilter.HEADER_NAME));
            // Downstream services also return the header; the gateway must not duplicate it.
            mutatedExchange.getResponse().getHeaders()
                    .add(CorrelationIdGlobalFilter.HEADER_NAME, "abc-123");
            return mutatedExchange.getResponse().setComplete();
        });

        result.block();

        assertThat(forwardedValue.get()).isEqualTo("abc-123");
        assertThat(exchange.getResponse().getHeaders().get(CorrelationIdGlobalFilter.HEADER_NAME))
                .containsExactly("abc-123");
    }

    @Test
    void generatesIdAndSanitizesUnsafeCharacters() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/public/pets")
                .header(CorrelationIdGlobalFilter.HEADER_NAME, "bad id<script>")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, mutatedExchange -> mutatedExchange.getResponse().setComplete())
                .block();

        assertThat(exchange.getResponse().getHeaders().get(CorrelationIdGlobalFilter.HEADER_NAME))
                .containsExactly("badidscript");
    }
}
