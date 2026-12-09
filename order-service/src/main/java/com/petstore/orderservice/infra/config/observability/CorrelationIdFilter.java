package com.petstore.orderservice.infra.config.observability;

import java.io.IOException;
import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Puts a correlation id into the SLF4J MDC for every request, so one log line
 * can be traced across services. The id comes from the {@code X-Correlation-Id}
 * header when present (for example, set by the API Gateway); otherwise a new
 * UUID is generated.
 *
 * <p>Runs before the security filter because it is registered with the highest
 * precedence. It must never throw: logging context should not break requests.</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String HEADER_NAME = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";

    private static final int MAX_LENGTH = 128;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String correlationId = normalize(request.getHeader(HEADER_NAME));

        MDC.put(MDC_KEY, correlationId);
        response.setHeader(HEADER_NAME, correlationId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }

    private String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return UUID.randomUUID().toString();
        }

        String value = raw.trim();
        if (value.length() > MAX_LENGTH) {
            value = value.substring(0, MAX_LENGTH);
        }

        // Keep only characters that are safe in logs and HTTP headers.
        value = value.replaceAll("[^A-Za-z0-9._-]", "");
        return value.isEmpty() ? UUID.randomUUID().toString() : value;
    }
}
