package com.petstore.paymentservice.api.rest.publ;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.petstore.paymentservice.api.dto.request.CreatePaymentRequest;
import com.petstore.paymentservice.api.dto.response.PaymentCallbackResponse;
import com.petstore.paymentservice.api.dto.response.PaymentResponse;
import com.petstore.paymentservice.domain.gateway.PaymentGateway;
import com.petstore.paymentservice.domain.gateway.PaymentGatewayRegistry;
import com.petstore.paymentservice.domain.gateway.model.NormalizedPaymentEvent;
import com.petstore.paymentservice.domain.gateway.model.PaymentWebhookCommand;
import com.petstore.paymentservice.domain.gateway.model.WebhookAck;
import com.petstore.paymentservice.domain.model.enums.PaymentMethod;
import com.petstore.paymentservice.domain.service.PaymentExecutionService;
import com.petstore.paymentservice.domain.service.PaymentService;
import com.petstore.paymentservice.domain.service.PaymentService.PaymentResult;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/public/payments")
@RequiredArgsConstructor
@Slf4j
public class PaymentPublicApi {

    private final PaymentService paymentService;
    private final PaymentGatewayRegistry gatewayRegistry;
    private final PaymentExecutionService executionService;

    @PostMapping
    public ResponseEntity<PaymentResponse> createPayment(
            @RequestBody CreatePaymentRequest request,
            HttpServletRequest httpRequest) {

        String ipAddress = getClientIp(httpRequest);
        PaymentMethod method = PaymentMethod.valueOf(request.getPaymentMethod().toUpperCase());
        PaymentResult result = paymentService.createPayment(request.getOrderId(), method, ipAddress);

        return ResponseEntity.ok(toPaymentResponse(result));
    }

    @GetMapping("/callback/{gateway}")
    public ResponseEntity<PaymentCallbackResponse> handleReturn(
            @PathVariable("gateway") String gatewayCode,
            @RequestParam Map<String, String> queryParams) {

        log.info("Client browser Return URL redirect received for [{}]: {}", gatewayCode, queryParams);
        try {
            PaymentCallbackResponse response = paymentService.handleReturn(gatewayCode, queryParams);
            if ("97".equals(response.getCode())) {
                return ResponseEntity.badRequest().body(response);
            }
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @RequestMapping(value = {"/webhook/{gateway}", "/ipn/{gateway}"}, method = {RequestMethod.POST, RequestMethod.GET})
    public ResponseEntity<?> handleWebhook(
            @PathVariable("gateway") String gatewayCode,
            @RequestBody(required = false) String rawPayload,
            @RequestParam(required = false) Map<String, String> queryParams,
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
                .queryParams(queryParams != null ? queryParams : Collections.emptyMap())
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

        try {
            executionService.processWebhookEvent(event, rawPayload);
        } catch (Exception e) {
            log.error("Internal error processing webhook event in executionService", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", "Internal error"));
        }

        WebhookAck ack = gateway.buildWebhookAck(event);
        return ResponseEntity.status(ack.httpStatus())
                .contentType(MediaType.parseMediaType(ack.contentType()))
                .body(ack.responseBody());
    }

    private PaymentResponse toPaymentResponse(PaymentResult result) {
        if (result == null) return null;
        return PaymentResponse.builder()
                .id(result.id())
                .orderId(result.orderId())
                .paymentUrl(result.paymentUrl())
                .status(result.status())
                .build();
    }

    private String getClientIp(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isBlank()) {
            return xForwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
