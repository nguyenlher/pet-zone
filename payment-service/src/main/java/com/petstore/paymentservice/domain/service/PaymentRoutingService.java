package com.petstore.paymentservice.domain.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petstore.paymentservice.domain.gateway.PaymentGateway;
import com.petstore.paymentservice.domain.gateway.PaymentGatewayRegistry;
import com.petstore.paymentservice.domain.model.Payment;
import com.petstore.paymentservice.domain.model.command.PaymentInitCommand;
import com.petstore.paymentservice.domain.model.command.PaymentInitResult;
import com.petstore.paymentservice.domain.model.enums.PaymentMethod;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;
import com.petstore.paymentservice.domain.repository.PaymentRepository;
import com.petstore.paymentservice.domain.service.internal.CodPaymentProcessor;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentRoutingService {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final CodPaymentProcessor codPaymentProcessor;
    private final PaymentGatewayRegistry gatewayRegistry;
    private final PaymentRepository paymentRepository;
    private final PaymentExecutionService executionService;

    @Transactional
    public PaymentInitResult initPayment(PaymentInitCommand command) {
        String code = command.getGatewayCode() != null ? command.getGatewayCode().trim().toUpperCase() : "COD";
        log.info("Initiating payment: orderId={}, amount={}, gatewayCode={}", command.getOrderId(), command.getAmount(), code);

        // 1. Phân luồng COD
        if ("COD".equalsIgnoreCase(code)) {
            return codPaymentProcessor.process(command);
        }

        // 2. Phân luồng Cổng thanh toán trực tuyến
        PaymentGateway gateway = gatewayRegistry.getGateway(code.toLowerCase());

        // Kiểm tra xem đã có payment cho orderId này chưa
        Optional<Payment> existingOpt = paymentRepository.findByOrderId(command.getOrderId());
        if (existingOpt.isPresent()) {
            Payment existing = existingOpt.get();
            if (existing.getStatus() == PaymentStatus.SUCCESS) {
                throw new IllegalStateException("Payment already completed for order: " + command.getOrderId());
            }
            if (existing.getStatus() == PaymentStatus.PENDING
                    && existing.getExpiredAt() != null
                    && existing.getExpiredAt().isAfter(LocalDateTime.now(VN_ZONE))) {
                PaymentInitResult result = gateway.initPayment(command);
                result.setPaymentId(existing.getId());
                return result;
            }
        }

        // Khởi tạo phiên thanh toán qua Gateway
        PaymentInitResult initResult = gateway.initPayment(command);

        PaymentMethod method;
        try {
            method = PaymentMethod.valueOf(code);
        } catch (Exception e) {
            method = PaymentMethod.BANK_TRANSFER;
        }

        LocalDateTime expiredAt = LocalDateTime.now(VN_ZONE).plusMinutes(15);
        Payment payment = Payment.builder()
                .orderId(command.getOrderId())
                .userId(command.getUserId())
                .transactionId(initResult.getTransactionId())
                .amount(command.getAmount())
                .currency(command.getCurrency() != null ? command.getCurrency() : "VND")
                .totalRefundedAmount(BigDecimal.ZERO)
                .accumulatedPaidAmount(BigDecimal.ZERO)
                .overpaidAmount(BigDecimal.ZERO)
                .paymentType(code)
                .paymentMethod(method)
                .status(PaymentStatus.PENDING)
                .expiredAt(expiredAt)
                .createdAt(LocalDateTime.now(VN_ZONE))
                .updatedAt(LocalDateTime.now(VN_ZONE))
                .build();

        Payment saved = paymentRepository.save(payment);
        initResult.setPaymentId(saved.getId());

        // Ghi lại payment attempt
        executionService.recordPaymentAttempt(
                saved.getId(),
                1,
                code.toLowerCase(),
                initResult.getTransactionId(),
                initResult.getPaymentUrl(),
                expiredAt
        );

        return initResult;
    }
}

