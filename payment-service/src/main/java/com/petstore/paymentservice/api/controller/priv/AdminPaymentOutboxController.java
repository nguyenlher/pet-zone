package com.petstore.paymentservice.api.controller.priv;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.petstore.paymentservice.domain.service.PaymentOutboxService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Admin controller for outbox operations including manual replay of failed events with audit logging.
 */
@RestController
@RequestMapping("/api/admin/outbox")
@RequiredArgsConstructor
@Slf4j
public class AdminPaymentOutboxController {

    private final PaymentOutboxService paymentOutboxService;

    @PostMapping("/events/{id}/replay")
    public ResponseEntity<Map<String, Object>> replayFailedEvent(
            @PathVariable UUID id,
            @RequestHeader(value = "X-User-Id", defaultValue = "SYSTEM_ADMIN") String adminUser
    ) {
        log.info("Admin action requested: Replay outbox event {} by user {}", id, adminUser);
        paymentOutboxService.replayFailedEvent(id, adminUser);

        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Outbox event successfully marked for replay",
                "eventId", id
        ));
    }
}
