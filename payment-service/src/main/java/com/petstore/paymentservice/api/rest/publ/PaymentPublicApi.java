package com.petstore.paymentservice.api.rest.publ;

import java.util.Collections;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.petstore.paymentservice.api.dto.request.CreatePaymentRequest;
import com.petstore.paymentservice.api.dto.response.PaymentCallbackResponse;
import com.petstore.paymentservice.api.dto.response.PaymentResponse;
import com.petstore.paymentservice.domain.model.enums.PaymentMethod;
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
    private final UnifiedPaymentWebhookPublicApi unifiedWebhookController;
    private final PaymentReturnCallbackPublicApi returnCallbackController;

    @PostMapping
    public ResponseEntity<PaymentResponse> createPayment(
            @RequestBody CreatePaymentRequest request,
            HttpServletRequest httpRequest) {

        String ipAddress = getClientIp(httpRequest);
        PaymentMethod method = PaymentMethod.valueOf(request.getPaymentMethod().toUpperCase());
        PaymentResult result = paymentService.createPayment(request.getOrderId(), method, ipAddress);

        return ResponseEntity.ok(toPaymentResponse(result));
    }

    @GetMapping("/callback/{paymentMethod}")
    public ResponseEntity<PaymentCallbackResponse> callback(
            @PathVariable String paymentMethod,
            @RequestParam Map<String, String> params) {

        log.info("Legacy/Direct callback received for [{}]: {}", paymentMethod, params);
        return returnCallbackController.handleReturn(paymentMethod.toLowerCase(), params);
    }

    @GetMapping("/ipn/{paymentMethod}")
    public ResponseEntity<?> ipn(
            @PathVariable String paymentMethod,
            @RequestParam Map<String, String> params,
            HttpServletRequest request) {

        log.info("Legacy IPN GET received for [{}]: {}", paymentMethod, params);
        return unifiedWebhookController.handleWebhook(paymentMethod.toLowerCase(), null, params, request);
    }

    @PostMapping("/webhook/{paymentMethod}")
    public ResponseEntity<?> webhookPost(
            @PathVariable String paymentMethod,
            @RequestBody(required = false) String rawPayload,
            @RequestParam(required = false) Map<String, String> queryParams,
            HttpServletRequest request) {

        log.info("Webhook POST received for [{}]: {}", paymentMethod, rawPayload);
        return unifiedWebhookController.handleWebhook(
                paymentMethod.toLowerCase(),
                rawPayload,
                queryParams != null ? queryParams : Collections.emptyMap(),
                request
        );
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
