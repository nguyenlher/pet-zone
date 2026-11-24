package com.petstore.paymentservice.domain.gateway;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class PaymentGatewayRegistry {

    private final Map<String, PaymentGateway> gateways = new ConcurrentHashMap<>();

    public PaymentGatewayRegistry(List<PaymentGateway> gatewayList) {
        for (PaymentGateway gateway : gatewayList) {
            String code = gateway.getGatewayCode().toLowerCase();
            if (gateways.containsKey(code)) {
                throw new IllegalStateException("Duplicate PaymentGateway detected for code: " + code);
            }
            gateways.put(code, gateway);
            log.info("Registered PaymentGateway: [{}] -> {}", code, gateway.getClass().getSimpleName());
        }
    }

    public PaymentGateway getGateway(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Gateway code cannot be null");
        }
        PaymentGateway g = gateways.get(code.toLowerCase());
        if (g == null) {
            throw new IllegalArgumentException("Unsupported gateway code: " + code);
        }
        return g;
    }

    public <T> Optional<T> findCapability(String code, Class<T> capabilityClass) {
        if (code == null) {
            return Optional.empty();
        }
        PaymentGateway g = gateways.get(code.toLowerCase());
        if (g != null && capabilityClass.isInstance(g)) {
            return Optional.of(capabilityClass.cast(g));
        }
        return Optional.empty();
    }

    public boolean supports(String code) {
        return code != null && gateways.containsKey(code.toLowerCase());
    }
}

