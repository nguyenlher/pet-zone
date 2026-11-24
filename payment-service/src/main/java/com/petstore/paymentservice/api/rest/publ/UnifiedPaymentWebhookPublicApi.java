package com.petstore.paymentservice.api.rest.publ;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.petstore.paymentservice.domain.gateway.PaymentGateway;
import com.petstore.paymentservice.domain.gateway.PaymentGatewayRegistry;
import com.petstore.paymentservice.domain.model.command.NormalizedPaymentEvent;
import com.petstore.paymentservice.domain.model.command.PaymentWebhookCommand;
import com.petstore.paymentservice.domain.model.command.WebhookAck;
import com.petstore.paymentservice.domain.service.PaymentExecutionService;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/public/payments")
@RequiredArgsConstructor
@Slf4j
public class UnifiedPaymentWebhookPublicApi {

    private final PaymentGatewayRegistry gatewayRegistry;
    private final PaymentExecutionService executionService;

    @RequestMapping(value = "/webhook/{gateway}", method = {RequestMethod.POST, RequestMethod.GET})
    public ResponseEntity<?> handleWebhook(
            @PathVariable("gateway") String gatewayCode,
            @RequestBody(required = false) String rawPayload,
            @RequestParam Map<String, String> queryParams,
            HttpServletRequest request) {

        log.info("Received Webhook/IPN for gateway [{}] via HTTP {}", gatewayCode, request.getMethod());

        PaymentGateway gateway;
        try {
            gateway = gatewayRegistry.getGateway(gatewayCode.toLowerCase());
        } catch (IllegalArgumentException e) {
            log.error("Unsupported gateway for webhook: {}", gatewayCode);
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        }

        Map<String, String> headers = new HashMap<>();
        Collections.list(request.getHeaderNames()).forEach(name ->
                headers.put(name.toLowerCase(), request.getHeader(name))
        );

        PaymentWebhookCommand command = PaymentWebhookCommand.builder()
                .gatewayCode(gatewayCode.toLowerCase())
                .httpMethod(request.getMethod())
                .rawPayload(rawPayload != null ? rawPayload : "")
                .queryParams(queryParams)
                .headers(headers)
                .build();

        NormalizedPaymentEvent event;
        try {
            event = gateway.parseAndVerifyWebhook(command);
        } catch (SecurityException e) {
            log.warn("Webhook signature verification failed for [{}]: {}", gatewayCode, e.getMessage());
            if ("vnpay".equalsIgnoreCase(gatewayCode)) {
                return ResponseEntity.ok(Map.of("RspCode", "97", "Message", "Invalid Checksum"));
            }
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Unauthorized signature"));
        } catch (Exception e) {
            log.error("Failed to parse webhook for [{}]", gatewayCode, e);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
        }

        // Xử lý sự kiện trong single DB transaction (Inbox + Payment state + Outbox)
        try {
            executionService.processWebhookEvent(event, rawPayload);
        } catch (Exception e) {
            log.error("Internal error processing webhook event in executionService", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", "Internal error"));
        }

        WebhookAck ack = gateway.buildWebhookAck(event);
        return ResponseEntity.status(ack.getHttpStatus())
                .contentType(MediaType.parseMediaType(ack.getContentType()))
                .body(ack.getResponseBody());
    }
}

