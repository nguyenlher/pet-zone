package com.petstore.paymentservice.domain.service.impl;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petstore.paymentservice.api.dto.response.PaymentCallbackResponse;
import com.petstore.paymentservice.domain.client.OrderClient;
import com.petstore.paymentservice.domain.client.OrderClient.OrderInfo;
import com.petstore.paymentservice.domain.gateway.PaymentGateway;
import com.petstore.paymentservice.domain.gateway.PaymentGatewayRegistry;
import com.petstore.paymentservice.domain.model.Payment;
import com.petstore.paymentservice.domain.gateway.model.PaymentInitCommand;
import com.petstore.paymentservice.domain.gateway.model.PaymentInitResult;
import com.petstore.paymentservice.domain.gateway.model.PaymentReturnResult;
import com.petstore.paymentservice.domain.model.enums.PaymentMethod;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;
import com.petstore.paymentservice.domain.repository.PaymentRepository;
import com.petstore.paymentservice.domain.service.PaymentExecutionService;
import com.petstore.paymentservice.domain.service.PaymentService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl implements PaymentService {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final PaymentGatewayRegistry gatewayRegistry;
    private final PaymentRepository paymentRepository;
    private final OrderClient orderClient;
    private final PaymentExecutionService executionService;

    @Override
    @Transactional
    public PaymentResult createPayment(UUID orderId, PaymentMethod method, String ipAddress) {
        log.info("Creating payment: orderId={}, method={}", orderId, method);
        OrderInfo order = orderClient.getOrder(orderId);
        BigDecimal amount = BigDecimal.valueOf(order.totalAmount());

        if (method == PaymentMethod.COD) {
            return createCodPayment(orderId, order.userId(), amount);
        }

        String gatewayCode = method.name().toLowerCase();
        PaymentGateway gateway = gatewayRegistry.getGateway(gatewayCode);

        PaymentInitCommand command = PaymentInitCommand.builder()
                .orderId(orderId)
                .userId(order.userId())
                .gatewayCode(gatewayCode)
                .amount(amount)
                .currency("VND")
                .clientIp(ipAddress)
                .build();

        Optional<Payment> existingOpt = paymentRepository.findByOrderId(orderId);
        if (existingOpt.isPresent()) {
            Payment existing = existingOpt.get();
            if (existing.getStatus() == PaymentStatus.SUCCESS) {
                throw new IllegalStateException("Payment already completed for order: " + orderId);
            }
            if (existing.getStatus() == PaymentStatus.PENDING
                    && existing.getExpiredAt() != null
                    && existing.getExpiredAt().isAfter(LocalDateTime.now(VN_ZONE))) {
                PaymentInitResult result = gateway.initPayment(command);
                return new PaymentResult(existing.getId(), orderId, result.paymentUrl(), existing.getStatus());
            }
        }

        PaymentInitResult initResult = gateway.initPayment(command);
        LocalDateTime now = LocalDateTime.now(VN_ZONE);
        LocalDateTime expiredAt = now.plusMinutes(15);

        Payment payment = Payment.builder()
                .orderId(orderId)
                .userId(order.userId())
                .transactionId(initResult.transactionId())
                .amount(amount)
                .currency("VND")
                .totalRefundedAmount(BigDecimal.ZERO)
                .accumulatedPaidAmount(BigDecimal.ZERO)
                .overpaidAmount(BigDecimal.ZERO)
                .paymentType(method.name())
                .paymentMethod(method)
                .status(PaymentStatus.PENDING)
                .expiredAt(expiredAt)
                .createdAt(now)
                .updatedAt(now)
                .build();

        Payment saved = paymentRepository.save(payment);
        executionService.recordPaymentAttempt(
                saved.getId(),
                1,
                gatewayCode,
                initResult.transactionId(),
                initResult.paymentUrl(),
                expiredAt
        );

        return new PaymentResult(saved.getId(), orderId, initResult.paymentUrl(), saved.getStatus());
    }

    @Override
    public PaymentCallbackResponse handleReturn(String gatewayCode, Map<String, String> queryParams) {
        PaymentGateway gateway = gatewayRegistry.getGateway(gatewayCode.toLowerCase());

        PaymentReturnResult returnResult = gateway.handleReturn(queryParams);

        if (!returnResult.signatureValid()) {
            return PaymentCallbackResponse.builder()
                    .code("97")
                    .message("Invalid Checksum")
                    .success(false)
                    .build();
        }

        Optional<Payment> paymentOpt = Optional.empty();
        if (returnResult.transactionId() != null) {
            paymentOpt = paymentRepository.findByTransactionId(returnResult.transactionId());
        }

        PaymentStatus status = paymentOpt.map(Payment::getStatus).orElse(PaymentStatus.PENDING);

        boolean isSuccess = status == PaymentStatus.SUCCESS || "00".equals(returnResult.responseCode());

        return PaymentCallbackResponse.builder()
                .code(returnResult.responseCode())
                .message(returnResult.message())
                .transactionId(returnResult.transactionId())
                .status(status.name())
                .success(isSuccess)
                .orderId(paymentOpt.map(Payment::getOrderId).orElse(returnResult.orderId()))
                .build();
    }

    @Override
    public Optional<Payment> getPaymentByOrderId(UUID orderId) {
        log.info("Checking payment status for orderId: {}", orderId);
        return paymentRepository.findByOrderId(orderId);
    }

    private PaymentResult createCodPayment(UUID orderId, UUID userId, BigDecimal amount) {
        Optional<Payment> existing = paymentRepository.findByOrderId(orderId);
        if (existing.isPresent()) {
            Payment p = existing.get();
            return new PaymentResult(p.getId(), p.getOrderId(), null, p.getStatus());
        }

        String txnId = "COD-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        LocalDateTime now = LocalDateTime.now(VN_ZONE);
        Payment payment = Payment.builder()
                .orderId(orderId)
                .userId(userId)
                .transactionId(txnId)
                .amount(amount)
                .currency("VND")
                .totalRefundedAmount(BigDecimal.ZERO)
                .accumulatedPaidAmount(BigDecimal.ZERO)
                .overpaidAmount(BigDecimal.ZERO)
                .paymentType(PaymentMethod.COD.name())
                .paymentMethod(PaymentMethod.COD)
                .status(PaymentStatus.PENDING)
                .createdAt(now)
                .updatedAt(now)
                .build();

        Payment saved = paymentRepository.save(payment);
        log.info("Created COD payment: id={}, orderId={}, txnId={}", saved.getId(), saved.getOrderId(), txnId);
        return new PaymentResult(saved.getId(), saved.getOrderId(), null, saved.getStatus());
    }
}
