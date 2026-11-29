package com.petstore.paymentservice.domain.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petstore.paymentservice.domain.gateway.PaymentGatewayRegistry;
import com.petstore.paymentservice.domain.gateway.RefundableGateway;
import com.petstore.paymentservice.domain.model.Payment;
import com.petstore.paymentservice.domain.gateway.model.NormalizedPaymentEvent;
import com.petstore.paymentservice.domain.gateway.model.PaymentRefundCommand;
import com.petstore.paymentservice.domain.gateway.model.PaymentRefundResult;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;
import com.petstore.paymentservice.domain.publisher.PaymentPublisher;
import com.petstore.paymentservice.domain.repository.PaymentRepository;
import com.petstore.paymentservice.domain.service.statemachine.PaymentStateMachine;
import com.petstore.paymentservice.infra.entity.PaymentAttemptEntity;
import com.petstore.paymentservice.infra.entity.RefundEntity;
import com.petstore.paymentservice.infra.entity.WebhookEventEntity;
import com.petstore.paymentservice.infra.repository.jpa.JpaPaymentAttemptRepository;
import com.petstore.paymentservice.infra.repository.jpa.JpaRefundRepository;
import com.petstore.paymentservice.infra.repository.jpa.JpaWebhookEventRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentExecutionService {

    private final PaymentRepository paymentRepository;
    private final JpaPaymentAttemptRepository attemptRepository;
    private final JpaWebhookEventRepository webhookEventRepository;
    private final JpaRefundRepository refundRepository;
    private final PaymentStateMachine stateMachine;
    private final PaymentPublisher paymentPublisher;
    private final PaymentGatewayRegistry gatewayRegistry;

    @Transactional
    public void recordPaymentAttempt(UUID paymentId, int attemptNumber, String gatewayCode,
                                     String gatewayTransactionId, String paymentUrl, LocalDateTime expiredAt) {
        PaymentAttemptEntity attempt = PaymentAttemptEntity.builder()
                .paymentId(paymentId)
                .attemptNumber(attemptNumber)
                .gatewayCode(gatewayCode)
                .gatewayTransactionId(gatewayTransactionId)
                .paymentUrl(paymentUrl)
                .status(PaymentStatus.PENDING.name())
                .expiredAt(expiredAt)
                .createdAt(LocalDateTime.now())
                .build();
        attemptRepository.save(attempt);
    }

    @Transactional
    public boolean processWebhookEvent(NormalizedPaymentEvent event, String rawPayloadMasked) {
        log.info("Processing normalized payment event: gateway={}, eventId={}, txnId={}, amount={}, status={}",
                event.gatewayCode(), event.eventId(), event.transactionId(), event.amount(), event.status());

        // 1. Kiểm tra Inbox (webhook_events)
        Optional<WebhookEventEntity> existingInbox = webhookEventRepository
                .findByGatewayCodeAndGatewayEventId(event.gatewayCode(), event.eventId());

        if (existingInbox.isPresent() && "PROCESSED".equals(existingInbox.get().getProcessingStatus())) {
            log.info("Webhook event [{}:{}] already processed. Idempotent skip.", event.gatewayCode(), event.eventId());
            return true;
        }

        // 2. Tìm payment theo transactionId
        Payment payment = null;
        if (event.transactionId() != null) {
            payment = paymentRepository.findByTransactionId(event.transactionId()).orElse(null);
        }

        // Nếu không tìm thấy bằng transactionId, thử tìm qua payment_attempts
        if (payment == null && event.transactionId() != null) {
            Optional<PaymentAttemptEntity> attemptOpt = attemptRepository
                    .findByGatewayCodeAndGatewayTransactionId(event.gatewayCode(), event.transactionId());
            if (attemptOpt.isPresent()) {
                payment = paymentRepository.findById(attemptOpt.get().getPaymentId()).orElse(null);
            }
        }

        // Ghi Inbox record
        WebhookEventEntity inboxEntity = WebhookEventEntity.builder()
                .paymentId(payment != null ? payment.getId() : null)
                .gatewayCode(event.gatewayCode())
                .gatewayEventId(event.eventId())
                .eventType(event.eventType())
                .rawPayloadMasked(rawPayloadMasked != null ? rawPayloadMasked : "{}")
                .processingStatus("PROCESSED")
                .receivedAt(LocalDateTime.now())
                .processedAt(LocalDateTime.now())
                .build();

        if (payment == null) {
            log.warn("Payment not found for transactionId: {}. Flagging for manual review.", event.transactionId());
            inboxEntity.setProcessingStatus("MANUAL_RECONCILIATION_REQUIRED");
            inboxEntity.setErrorMessage("Payment not found for transactionId=" + event.transactionId());
            webhookEventRepository.save(inboxEntity);
            return true;
        }

        // 3. Kiểm tra trạng thái hiện tại
        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            log.info("Payment {} is already SUCCESS. Saving inbox and returning true.", payment.getId());
            webhookEventRepository.save(inboxEntity);
            return true;
        }

        if (payment.getStatus() == PaymentStatus.EXPIRED || payment.getStatus() == PaymentStatus.FAILED) {
            log.warn("Late payment received for expired/failed payment: id={}, currentStatus={}", payment.getId(), payment.getStatus());
            inboxEntity.setProcessingStatus("UNMATCHED_LATE_PAYMENT");
            inboxEntity.setErrorMessage("Late payment received for status=" + payment.getStatus());
            webhookEventRepository.save(inboxEntity);
            return true;
        }

        // 4. Kiểm tra số tiền chuyển
        if (event.status() == PaymentStatus.SUCCESS) {
            if (event.amount() != null && event.amount().compareTo(payment.getAmount()) < 0) {
                log.warn("Insufficient payment amount for payment {}. Expected: {}, Received: {}",
                        payment.getId(), payment.getAmount(), event.amount());
                payment.setAccumulatedPaidAmount(event.amount());
                payment.setUpdatedAt(LocalDateTime.now());
                paymentRepository.save(payment);

                inboxEntity.setProcessingStatus("INSUFFICIENT_AMOUNT");
                inboxEntity.setErrorMessage("Expected=" + payment.getAmount() + ", received=" + event.amount());
                webhookEventRepository.save(inboxEntity);
                return true;
            }

            if (event.amount() != null && event.amount().compareTo(payment.getAmount()) > 0) {
                payment.setOverpaidAmount(event.amount().subtract(payment.getAmount()));
                log.info("Payment {} overpaid by {}", payment.getId(), payment.getOverpaidAmount());
            }

            // State Machine check
            stateMachine.validateTransition(payment.getStatus(), PaymentStatus.SUCCESS);
            payment.setStatus(PaymentStatus.SUCCESS);
            payment.setAccumulatedPaidAmount(event.amount());
            payment.setUpdatedAt(LocalDateTime.now());
            Payment saved = paymentRepository.save(payment);

            webhookEventRepository.save(inboxEntity);

            // Publish Outbox Event
            try {
                paymentPublisher.publishPaymentSucceeded(saved);
                log.info("Published payment.succeeded event for order: {}", saved.getOrderId());
            } catch (Exception e) {
                log.error("Failed to publish payment.succeeded outbox event", e);
            }
        } else {
            // Failed payment event
            payment.setStatus(PaymentStatus.FAILED);
            payment.setUpdatedAt(LocalDateTime.now());
            Payment saved = paymentRepository.save(payment);
            webhookEventRepository.save(inboxEntity);

            try {
                paymentPublisher.publishPaymentFailed(saved, event.rawMessage());
                log.info("Published payment.failed event for order: {}", saved.getOrderId());
            } catch (Exception e) {
                log.error("Failed to publish payment.failed outbox event", e);
            }
        }

        return true;
    }

    @Transactional
    public void confirmCodPayment(UUID orderId) {
        log.info("Confirming COD payment for order: {}", orderId);
        Payment payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new IllegalArgumentException("COD Payment not found for order: " + orderId));

        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            log.info("COD payment for order {} already confirmed.", orderId);
            return;
        }

        stateMachine.validateTransition(payment.getStatus(), PaymentStatus.SUCCESS);
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setUpdatedAt(LocalDateTime.now());
        Payment saved = paymentRepository.save(payment);

        paymentPublisher.publishPaymentSucceeded(saved);
        log.info("Successfully confirmed COD payment for order: {}", orderId);
    }

    public PaymentRefundResult executeRefund(PaymentRefundCommand command) {
        log.info("Executing refund for payment: {}, amount: {}, channel: {}",
                command.paymentId(), command.refundAmount(), command.refundChannel());

        // Transaction 1: Kiểm tra & đặt chỗ (Non-blocking DB)
        Payment payment = prepareRefundReservation(command);

        // Xử lý hoàn tiền thủ công (MANUAL)
        if ("MANUAL".equalsIgnoreCase(command.refundChannel())) {
            return finalizeManualRefund(payment, command);
        }

        // Xử lý hoàn tiền qua Gateway (GATEWAY_API) - gọi ngoài transaction
        Optional<RefundableGateway> refundableOpt = gatewayRegistry
                .findCapability(payment.getPaymentType(), RefundableGateway.class);

        if (refundableOpt.isEmpty()) {
            // Thử bằng paymentMethod name
            refundableOpt = gatewayRegistry.findCapability(payment.getPaymentMethod().name().toLowerCase(), RefundableGateway.class);
        }

        if (refundableOpt.isEmpty()) {
            rollbackRefundReservation(payment, command.idempotencyKey(), "Gateway does not support automated refund");
            return PaymentRefundResult.builder()
                    .success(false)
                    .refundStatus("FAILED")
                    .message("Gateway does not support automated refund")
                    .build();
        }

        PaymentRefundResult gatewayResult;
        try {
            gatewayResult = refundableOpt.get().refund(command);
        } catch (Exception e) {
            log.error("Error calling gateway refund API", e);
            rollbackRefundReservation(payment, command.idempotencyKey(), e.getMessage());
            return PaymentRefundResult.builder()
                    .success(false)
                    .refundStatus("FAILED")
                    .message("Gateway refund error: " + e.getMessage())
                    .build();
        }

        // Transaction 2: Cập nhật kết quả từ Gateway
        return finalizeGatewayRefund(payment, command, gatewayResult);
    }

    @Transactional
    public Payment prepareRefundReservation(PaymentRefundCommand command) {
        Optional<RefundEntity> existing = refundRepository.findByIdempotencyKey(command.idempotencyKey());
        if (existing.isPresent()) {
            throw new IllegalStateException("Refund request with idempotencyKey already exists: " + command.idempotencyKey());
        }

        Payment payment = paymentRepository.findById(command.paymentId())
                .orElseThrow(() -> new IllegalArgumentException("Payment not found: " + command.paymentId()));

        if (payment.getStatus() != PaymentStatus.SUCCESS && payment.getStatus() != PaymentStatus.PARTIALLY_REFUNDED) {
            throw new IllegalStateException("Payment status is not eligible for refund: " + payment.getStatus());
        }

        BigDecimal newTotal = payment.getTotalRefundedAmount().add(command.refundAmount());
        if (newTotal.compareTo(payment.getAmount()) > 0) {
            throw new IllegalArgumentException(String.format("Refund amount [%s] exceeds available refundable balance [%s]",
                    command.refundAmount(), payment.getAmount().subtract(payment.getTotalRefundedAmount())));
        }

        RefundEntity refundEntity = RefundEntity.builder()
                .paymentId(payment.getId())
                .idempotencyKey(command.idempotencyKey())
                .refundAmount(command.refundAmount())
                .currency(command.currency() != null ? command.currency() : "VND")
                .refundChannel(command.refundChannel() != null ? command.refundChannel() : "GATEWAY_API")
                .status("PENDING")
                .reason(command.reason())
                .requestedBy(command.requestedBy())
                .createdAt(LocalDateTime.now())
                .build();
        refundRepository.save(refundEntity);

        payment.setStatus(PaymentStatus.REFUND_PENDING);
        payment.setUpdatedAt(LocalDateTime.now());
        return paymentRepository.save(payment);
    }

    @Transactional
    public PaymentRefundResult finalizeManualRefund(Payment payment, PaymentRefundCommand command) {
        RefundEntity refund = refundRepository.findByIdempotencyKey(command.idempotencyKey())
                .orElseThrow(() -> new IllegalStateException("Refund entity not found"));

        refund.setStatus("COMPLETED");
        refund.setGatewayRefundId(command.bankReferenceNo() != null ? command.bankReferenceNo() : "MANUAL-" + System.currentTimeMillis());
        refund.setUpdatedAt(LocalDateTime.now());
        refundRepository.save(refund);

        BigDecimal newTotal = payment.getTotalRefundedAmount().add(command.refundAmount());
        payment.setTotalRefundedAmount(newTotal);

        PaymentStatus newStatus = newTotal.compareTo(payment.getAmount()) >= 0 ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED;
        payment.setStatus(newStatus);
        payment.setUpdatedAt(LocalDateTime.now());
        paymentRepository.save(payment);

        return PaymentRefundResult.builder()
                .success(true)
                .refundStatus("COMPLETED")
                .gatewayRefundId(refund.getGatewayRefundId())
                .message("Manual refund recorded successfully")
                .build();
    }

    @Transactional
    public PaymentRefundResult finalizeGatewayRefund(Payment payment, PaymentRefundCommand command, PaymentRefundResult gatewayResult) {
        RefundEntity refund = refundRepository.findByIdempotencyKey(command.idempotencyKey())
                .orElseThrow(() -> new IllegalStateException("Refund entity not found"));

        if (gatewayResult.success()) {
            refund.setStatus("COMPLETED");
            refund.setGatewayRefundId(gatewayResult.gatewayRefundId());
            refund.setUpdatedAt(LocalDateTime.now());
            refundRepository.save(refund);

            BigDecimal newTotal = payment.getTotalRefundedAmount().add(command.refundAmount());
            payment.setTotalRefundedAmount(newTotal);
            PaymentStatus newStatus = newTotal.compareTo(payment.getAmount()) >= 0 ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED;
            payment.setStatus(newStatus);
            payment.setUpdatedAt(LocalDateTime.now());
            paymentRepository.save(payment);

            return gatewayResult;
        } else {
            refund.setStatus("FAILED");
            refund.setReason(gatewayResult.message());
            refund.setUpdatedAt(LocalDateTime.now());
            refundRepository.save(refund);

            // Phục hồi lại trạng thái trước khi refund
            PaymentStatus rollbackStatus = payment.getTotalRefundedAmount().compareTo(BigDecimal.ZERO) > 0
                    ? PaymentStatus.PARTIALLY_REFUNDED : PaymentStatus.SUCCESS;
            payment.setStatus(rollbackStatus);
            payment.setUpdatedAt(LocalDateTime.now());
            paymentRepository.save(payment);

            return gatewayResult;
        }
    }

    @Transactional
    public void rollbackRefundReservation(Payment payment, String idempotencyKey, String reason) {
        refundRepository.findByIdempotencyKey(idempotencyKey).ifPresent(refund -> {
            refund.setStatus("FAILED");
            refund.setReason(reason);
            refund.setUpdatedAt(LocalDateTime.now());
            refundRepository.save(refund);
        });

        PaymentStatus rollbackStatus = payment.getTotalRefundedAmount().compareTo(BigDecimal.ZERO) > 0
                ? PaymentStatus.PARTIALLY_REFUNDED : PaymentStatus.SUCCESS;
        payment.setStatus(rollbackStatus);
        payment.setUpdatedAt(LocalDateTime.now());
        paymentRepository.save(payment);
    }
}

