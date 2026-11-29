package com.petstore.orderservice.unit.infra.worker;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RDelayedQueue;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import com.petstore.orderservice.api.dto.response.PaymentStatusResponse;
import com.petstore.orderservice.domain.model.Order;
import com.petstore.orderservice.domain.model.enums.OrderStatus;
import com.petstore.orderservice.domain.publisher.OrderPublisher;
import com.petstore.orderservice.domain.repository.OrderRepository;
import com.petstore.orderservice.domain.service.OrderPersistenceService;
import com.petstore.orderservice.domain.service.impl.OrderDelayQueueServiceImpl;
import com.petstore.orderservice.domain.client.PaymentClient;
import com.petstore.orderservice.infra.worker.OrderPaymentTimeoutWorker;
import com.petstore.orderservice.utils.properties.OrderTimeoutProperties;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(MockitoExtension.class)
class OrderPaymentTimeoutWorkerTest {

    @Mock
    private RedissonClient redissonClient;

    @Mock
    private RLock rLock;

    @Mock
    private RAtomicLong retryCounter;

    @Mock
    private RDelayedQueue<String> delayedQueue;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderPersistenceService orderPersistenceService;

    @Mock
    private OrderPublisher orderPublisher;

    @Mock
    private OrderDelayQueueServiceImpl orderDelayQueueService;

    @Mock
    private OrderTimeoutProperties timeoutProperties;

    @Mock
    private PaymentClient paymentClient;

    private OrderPaymentTimeoutWorker worker;

    @BeforeEach
    void setUp() throws InterruptedException {
        when(redissonClient.getLock(anyString())).thenReturn(rLock);
        when(rLock.tryLock(anyLong(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        when(rLock.isHeldByCurrentThread()).thenReturn(true);

        worker = new OrderPaymentTimeoutWorker(
                redissonClient,
                orderRepository,
                orderPersistenceService,
                orderPublisher,
                orderDelayQueueService,
                timeoutProperties,
                paymentClient
        );
    }

    @Test
    @DisplayName("Should cancel order and publish event when payment-service returns no payment or unpaid status")
    void handleTimeoutOrder_paymentUnpaid_cancelsOrder() {
        UUID orderId = UUID.randomUUID();
        Order order = Order.builder()
                .id(orderId)
                .status(OrderStatus.PENDING_PAYMENT)
                .build();

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(paymentClient.getPaymentStatus(orderId)).thenReturn(Optional.of(
                PaymentStatusResponse.builder().orderId(orderId).status("PENDING").build()
        ));
        when(timeoutProperties.getPaymentTimeoutMinutes()).thenReturn(15L);
        when(redissonClient.getAtomicLong(anyString())).thenReturn(retryCounter);

        worker.handleTimeoutOrder(orderId);

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        verify(orderPersistenceService).saveOrder(order);
        verify(orderPublisher).publishOrderCancelled(eq(order), anyString());
    }

    @Test
    @DisplayName("Should NOT cancel order when payment-service reports payment SUCCESS")
    void handleTimeoutOrder_paymentAlreadySuccess_skipsCancellation() {
        UUID orderId = UUID.randomUUID();
        Order order = Order.builder()
                .id(orderId)
                .status(OrderStatus.PENDING_PAYMENT)
                .build();

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(paymentClient.getPaymentStatus(orderId)).thenReturn(Optional.of(
                PaymentStatusResponse.builder().orderId(orderId).status("SUCCESS").build()
        ));
        when(redissonClient.getAtomicLong(anyString())).thenReturn(retryCounter);

        worker.handleTimeoutOrder(orderId);

        assertEquals(OrderStatus.PENDING_PAYMENT, order.getStatus());
        verify(orderPersistenceService, never()).saveOrder(any());
        verify(orderPublisher, never()).publishOrderCancelled(any(), anyString());
    }

    @Test
    @DisplayName("Should NOT cancel order and schedule retry when payment-service is unreachable")
    void handleTimeoutOrder_paymentServiceThrowsError_reschedulesRetryWithoutCancelling() {
        UUID orderId = UUID.randomUUID();
        Order order = Order.builder()
                .id(orderId)
                .status(OrderStatus.PENDING_PAYMENT)
                .build();

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(paymentClient.getPaymentStatus(orderId)).thenThrow(new RuntimeException("Connection refused"));
        when(timeoutProperties.getMaxRetryAttempts()).thenReturn(3);
        when(timeoutProperties.getRetryDelayMinutes()).thenReturn(2L);
        when(redissonClient.getAtomicLong(anyString())).thenReturn(retryCounter);
        when(retryCounter.incrementAndGet()).thenReturn(1L);
        when(orderDelayQueueService.getDelayedQueue()).thenReturn(delayedQueue);

        worker.handleTimeoutOrder(orderId);

        assertEquals(OrderStatus.PENDING_PAYMENT, order.getStatus());
        verify(orderPersistenceService, never()).saveOrder(any());
        verify(orderPublisher, never()).publishOrderCancelled(any(), anyString());
        verify(delayedQueue).offer(eq(orderId.toString()), eq(2L), eq(TimeUnit.MINUTES));
    }
}
