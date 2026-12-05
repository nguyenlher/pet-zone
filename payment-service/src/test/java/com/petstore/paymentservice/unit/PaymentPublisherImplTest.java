package com.petstore.paymentservice.unit;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.verify;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.petstore.paymentservice.domain.model.Payment;
import com.petstore.paymentservice.domain.model.enums.PaymentMethod;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;
import com.petstore.paymentservice.infra.outbox.PaymentOutboxService;
import com.petstore.paymentservice.infra.publisher.impl.PaymentPublisherImpl;
import com.petstore.paymentservice.infra.publisher.message.payment.PaymentSucceededMessage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@ExtendWith(MockitoExtension.class)
class PaymentPublisherImplTest {

    @Mock
    private PaymentOutboxService paymentOutboxService;

    private PaymentPublisherImpl paymentPublisher;

    @BeforeEach
    void setUp() {
        paymentPublisher = new PaymentPublisherImpl(paymentOutboxService);
        ReflectionTestUtils.setField(paymentPublisher, "paymentSucceededTopic", "payment.succeeded");
        ReflectionTestUtils.setField(paymentPublisher, "paymentFailedTopic", "payment.failed");
        ReflectionTestUtils.setField(paymentPublisher, "paymentCancelledTopic", "payment.cancelled");
    }

    @Test
    void publishPaymentSucceeded_RecordsOutboxEventWithEnvelope() {
        UUID orderId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        Payment payment = Payment.builder()
                .id(paymentId)
                .orderId(orderId)
                .userId(userId)
                .amount(BigDecimal.valueOf(150000.0))
                .status(PaymentStatus.SUCCESS)
                .paymentMethod(PaymentMethod.VNPAY)
                .transactionId("VNPAY-TRANS-999")
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        paymentPublisher.publishPaymentSucceeded(payment);

        ArgumentCaptor<PaymentSucceededMessage> messageCaptor = ArgumentCaptor.forClass(PaymentSucceededMessage.class);
        verify(paymentOutboxService).recordEvent(
                eq("PAYMENT"),
                eq(orderId.toString()),
                eq("payment.succeeded"),
                eq("payment.succeeded"),
                messageCaptor.capture(),
                eq(null));

        PaymentSucceededMessage sentMessage = messageCaptor.getValue();
        assertNotNull(sentMessage);
        assertNotNull(sentMessage.getEventId());
        assertNotNull(sentMessage.getTimestamp());
        assertEquals(orderId, sentMessage.getOrderId());
        assertEquals(paymentId, sentMessage.getPaymentId());
        assertEquals("VNPAY-TRANS-999", sentMessage.getTransactionId());
        assertEquals(userId, sentMessage.getUserId());
    }
}
