package com.petstore.paymentservice.domain.service.internal;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.petstore.paymentservice.domain.model.Payment;
import com.petstore.paymentservice.domain.model.command.PaymentInitCommand;
import com.petstore.paymentservice.domain.model.command.PaymentInitResult;
import com.petstore.paymentservice.domain.model.enums.PaymentMethod;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;
import com.petstore.paymentservice.domain.repository.PaymentRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class CodPaymentProcessor implements InternalPaymentProcessor {

    private final PaymentRepository paymentRepository;

    @Override
    public boolean supports(String paymentType) {
        return "COD".equalsIgnoreCase(paymentType);
    }

    @Override
    public PaymentInitResult process(PaymentInitCommand command) {
        Optional<Payment> existing = paymentRepository.findByOrderId(command.getOrderId());
        if (existing.isPresent()) {
            Payment p = existing.get();
            return PaymentInitResult.builder()
                    .paymentId(p.getId())
                    .transactionId(p.getTransactionId())
                    .paymentUrl(null)
                    .displayType("NONE")
                    .status(p.getStatus())
                    .build();
        }

        String txnId = "COD-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        Payment payment = Payment.builder()
                .orderId(command.getOrderId())
                .userId(command.getUserId())
                .transactionId(txnId)
                .amount(command.getAmount())
                .currency(command.getCurrency() != null ? command.getCurrency() : "VND")
                .totalRefundedAmount(BigDecimal.ZERO)
                .accumulatedPaidAmount(BigDecimal.ZERO)
                .overpaidAmount(BigDecimal.ZERO)
                .paymentType("COD")
                .paymentMethod(PaymentMethod.COD)
                .status(PaymentStatus.PENDING)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        Payment saved = paymentRepository.save(payment);
        log.info("Created COD payment: id={}, orderId={}, txnId={}", saved.getId(), saved.getOrderId(), txnId);

        return PaymentInitResult.builder()
                .paymentId(saved.getId())
                .transactionId(saved.getTransactionId())
                .paymentUrl(null)
                .displayType("NONE")
                .status(PaymentStatus.PENDING)
                .build();
    }
}

