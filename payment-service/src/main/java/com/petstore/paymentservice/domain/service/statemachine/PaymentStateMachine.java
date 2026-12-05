package com.petstore.paymentservice.domain.service.statemachine;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.petstore.paymentservice.domain.model.enums.PaymentStatus;

import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class PaymentStateMachine {

    private static final Map<PaymentStatus, Set<PaymentStatus>> VALID_TRANSITIONS = new EnumMap<>(PaymentStatus.class);

    static {
        // PENDING can transition to SUCCESS, FAILED, EXPIRED, CANCELLED
        VALID_TRANSITIONS.put(PaymentStatus.PENDING, EnumSet.of(
                PaymentStatus.SUCCESS,
                PaymentStatus.FAILED,
                PaymentStatus.EXPIRED,
                PaymentStatus.CANCELLED
        ));

        // SUCCESS can transition to REFUND_PENDING
        VALID_TRANSITIONS.put(PaymentStatus.SUCCESS, EnumSet.of(
                PaymentStatus.REFUND_PENDING
        ));

        // REFUND_PENDING can transition to PARTIALLY_REFUNDED, REFUNDED, or back to SUCCESS (if refund rejected)
        VALID_TRANSITIONS.put(PaymentStatus.REFUND_PENDING, EnumSet.of(
                PaymentStatus.PARTIALLY_REFUNDED,
                PaymentStatus.REFUNDED,
                PaymentStatus.SUCCESS
        ));

        // PARTIALLY_REFUNDED can transition to REFUND_PENDING (another refund attempt)
        VALID_TRANSITIONS.put(PaymentStatus.PARTIALLY_REFUNDED, EnumSet.of(
                PaymentStatus.REFUND_PENDING
        ));

        // Terminal states have no valid outward transitions
        VALID_TRANSITIONS.put(PaymentStatus.FAILED, Collections.emptySet());
        VALID_TRANSITIONS.put(PaymentStatus.EXPIRED, Collections.emptySet());
        VALID_TRANSITIONS.put(PaymentStatus.REFUNDED, Collections.emptySet());
        VALID_TRANSITIONS.put(PaymentStatus.CANCELLED, Collections.emptySet());
    }

    public boolean canTransition(PaymentStatus current, PaymentStatus next) {
        if (current == null || next == null) {
            return false;
        }
        if (current == next) {
            return true; // Idempotent check
        }
        Set<PaymentStatus> allowed = VALID_TRANSITIONS.get(current);
        return allowed != null && allowed.contains(next);
    }

    public void validateTransition(PaymentStatus current, PaymentStatus next) {
        if (!canTransition(current, next)) {
            String msg = String.format("Invalid payment state transition from [%s] to [%s]", current, next);
            log.error(msg);
            throw new IllegalStateException(msg);
        }
    }
}

