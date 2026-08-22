package com.petstore.paymentservice.infra.publisher.impl;

import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.petstore.paymentservice.domain.model.Payment;
import com.petstore.paymentservice.domain.publisher.PaymentPublisher;
import com.petstore.paymentservice.domain.service.PaymentOutboxService;
import com.petstore.paymentservice.infra.publisher.message.payment.PaymentCancelledMessage;
import com.petstore.paymentservice.infra.publisher.message.payment.PaymentFailedMessage;
import com.petstore.paymentservice.infra.publisher.message.payment.PaymentSucceededMessage;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentPublisherImpl implements PaymentPublisher {

    private static final String AGGREGATE_TYPE = "PAYMENT";

    private final PaymentOutboxService paymentOutboxService;

    @Value("${app.kafka.topics.payment.succeeded:payment.succeeded}")
    private String paymentSucceededTopic;

    @Value("${app.kafka.topics.payment.failed:payment.failed}")
    private String paymentFailedTopic;

    @Value("${app.kafka.topics.payment.cancelled:${app.kafka.topics.payment.canceled:payment.cancelled}}")
    private String paymentCancelledTopic;

    @Override
    public void publishPaymentSucceeded(Payment payment) {
        UUID eventId = UUID.randomUUID();
        var message = PaymentSucceededMessage.builder()
                .eventId(eventId)
                .timestamp(Instant.now())
                .orderId(payment.getOrderId())
                .paymentId(payment.getId())
                .transactionId(payment.getTransactionId())
                .userId(payment.getUserId())
                .build();

        paymentOutboxService.recordEvent(
                AGGREGATE_TYPE,
                payment.getOrderId().toString(),
                paymentSucceededTopic,
                paymentSucceededTopic,
                message,
                null
        );
        log.info("Recorded payment succeeded outbox event: eventId={}, orderId={}", eventId, payment.getOrderId());
    }

    @Override
    public void publishPaymentFailed(Payment payment, String reason) {
        UUID eventId = UUID.randomUUID();
        var message = PaymentFailedMessage.builder()
                .eventId(eventId)
                .timestamp(Instant.now())
                .orderId(payment.getOrderId())
                .paymentId(payment.getId())
                .reason(reason)
                .build();

        paymentOutboxService.recordEvent(
                AGGREGATE_TYPE,
                payment.getOrderId().toString(),
                paymentFailedTopic,
                paymentFailedTopic,
                message,
                null
        );
        log.info("Recorded payment failed outbox event: eventId={}, orderId={}, reason={}", eventId, payment.getOrderId(), reason);
    }

    @Override
    public void publishPaymentCancelled(Payment payment) {
        UUID eventId = UUID.randomUUID();
        var message = PaymentCancelledMessage.builder()
                .eventId(eventId)
                .timestamp(Instant.now())
                .orderId(payment.getOrderId())
                .paymentId(payment.getId())
                .build();

        paymentOutboxService.recordEvent(
                AGGREGATE_TYPE,
                payment.getOrderId().toString(),
                paymentCancelledTopic,
                paymentCancelledTopic,
                message,
                null
        );
        log.info("Recorded payment cancelled outbox event: eventId={}, orderId={}", eventId, payment.getOrderId());
    }
}

