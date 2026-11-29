package com.petstore.paymentservice.api.rest.priv;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.petstore.paymentservice.api.dto.request.CreatePaymentRequest;
import com.petstore.paymentservice.api.dto.request.RefundRequest;
import com.petstore.paymentservice.api.dto.response.PaymentResponse;
import com.petstore.paymentservice.api.dto.response.PaymentStatusResponse;
import com.petstore.paymentservice.api.dto.response.RefundResponse;
import com.petstore.paymentservice.domain.gateway.model.PaymentRefundCommand;
import com.petstore.paymentservice.domain.gateway.model.PaymentRefundResult;
import com.petstore.paymentservice.domain.model.enums.PaymentMethod;
import com.petstore.paymentservice.domain.service.PaymentExecutionService;
import com.petstore.paymentservice.domain.service.PaymentService;
import com.petstore.paymentservice.domain.service.PaymentService.PaymentResult;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Private Payment Controller for inter-service communication
 * Used by other microservices (order-service, etc.) to create payments and refunds
 */
@RestController
@RequestMapping("/private/payments")
@RequiredArgsConstructor
@Slf4j
public class PaymentPrivateApi {

    private final PaymentService paymentService;
    private final PaymentExecutionService executionService;

    @PostMapping
    public ResponseEntity<PaymentResponse> createPayment(@RequestBody CreatePaymentRequest request) {
        log.info("Private API: Creating payment for order: {}", request.getOrderId());

        String ipAddress = "127.0.0.1"; // Internal service call
        PaymentMethod method = PaymentMethod.valueOf(request.getPaymentMethod().toUpperCase());

        PaymentResult result = paymentService.createPayment(request.getOrderId(), method, ipAddress);
        return ResponseEntity.ok(toPaymentResponse(result));
    }

    @GetMapping("/orders/{orderId}/status")
    public ResponseEntity<PaymentStatusResponse> getPaymentStatusByOrderId(@PathVariable UUID orderId) {
        log.info("Private API: Getting payment status for order: {}", orderId);
        return paymentService.getPaymentByOrderId(orderId)
                .map(payment -> ResponseEntity.ok(PaymentStatusResponse.builder()
                        .orderId(payment.getOrderId())
                        .status(payment.getStatus())
                        .transactionId(payment.getTransactionId())
                        .build()))
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/orders/{orderId}/confirm-cod")
    public ResponseEntity<Map<String, Object>> confirmCodPayment(@PathVariable UUID orderId) {
        log.info("Private API: Confirming COD payment for order: {}", orderId);
        executionService.confirmCodPayment(orderId);
        return ResponseEntity.ok(Map.of("success", true, "message", "COD payment confirmed"));
    }

    @PostMapping("/{id}/refund")
    public ResponseEntity<RefundResponse> executeRefund(
            @PathVariable UUID id,
            @RequestBody RefundRequest request) {
        PaymentRefundCommand command = PaymentRefundCommand.builder()
                .paymentId(id)
                .idempotencyKey(request.getIdempotencyKey())
                .refundAmount(request.getRefundAmount())
                .currency(request.getCurrency() != null ? request.getCurrency() : "VND")
                .reason(request.getReason())
                .refundChannel(request.getRefundChannel() != null ? request.getRefundChannel() : "GATEWAY_API")
                .bankReferenceNo(request.getBankReferenceNo())
                .requestedBy(request.getRequestedBy())
                .build();
        log.info("Private API: Executing refund for payment: {}, amount: {}", id, command.refundAmount());
        PaymentRefundResult result = executionService.executeRefund(command);
        return ResponseEntity.ok(RefundResponse.builder()
                .success(result.success())
                .refundStatus(result.refundStatus())
                .gatewayRefundId(result.gatewayRefundId())
                .message(result.message())
                .build());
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
}
