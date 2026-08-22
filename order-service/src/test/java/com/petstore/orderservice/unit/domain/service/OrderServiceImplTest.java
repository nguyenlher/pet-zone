package com.petstore.orderservice.unit.domain.service;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.InOrder;
import org.mockito.Mock;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import com.petstore.orderservice.api.dto.ProductDTO;
import com.petstore.orderservice.domain.model.Order;
import com.petstore.orderservice.domain.model.OrderItem;
import com.petstore.orderservice.domain.model.OrderShippingDetail;
import com.petstore.orderservice.domain.model.enums.ItemType;
import com.petstore.orderservice.domain.model.enums.OrderStatus;
import com.petstore.orderservice.domain.publisher.OrderPublisher;
import com.petstore.orderservice.domain.repository.OrderRepository;
import com.petstore.orderservice.domain.service.OrderDelayQueueService;
import com.petstore.orderservice.domain.service.OrderPersistenceService;
import com.petstore.orderservice.domain.service.impl.OrderServiceImpl;
import com.petstore.orderservice.exception.InsufficientStockException;
import com.petstore.orderservice.infra.client.PetServiceClient;
import com.petstore.orderservice.infra.repository.jpa.JpaProcessedEventRepository;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {

    @Mock
    private PetServiceClient petServiceClient;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderPersistenceService orderPersistenceService;

    @Mock
    private OrderPublisher orderPublisher;

    @Mock
    private OrderDelayQueueService orderDelayQueueService;

    @Mock
    private org.redisson.api.RedissonClient redissonClient;

    @Mock
    private JpaProcessedEventRepository processedEventRepository;

    private OrderServiceImpl orderService;

    private UUID userId;
    private UUID productAId;
    private UUID productBId;
    private UUID productCId;
    private OrderShippingDetail shippingDetail;

    @BeforeEach
    void setUp() {
        orderService = new OrderServiceImpl(
                petServiceClient,
                orderRepository,
                orderPersistenceService,
                orderPublisher,
                orderDelayQueueService,
                redissonClient,
                processedEventRepository
        );


        userId = UUID.randomUUID();
        productAId = UUID.randomUUID();
        productBId = UUID.randomUUID();
        productCId = UUID.randomUUID();

        shippingDetail = OrderShippingDetail.builder()
                .name("John Doe")
                .phone("0912345678")
                .address("123 Main St")
                .city("HCM")
                .paymentMethod("vnpay")
                .build();
    }

    private List<OrderItem> createThreeItems() {
        return List.of(
                OrderItem.builder()
                        .itemType(ItemType.PRODUCT)
                        .itemId(productAId)
                        .quantity(2)
                        .build(),
                OrderItem.builder()
                        .itemType(ItemType.PRODUCT)
                        .itemId(productBId)
                        .quantity(5)
                        .build(),
                OrderItem.builder()
                        .itemType(ItemType.PRODUCT)
                        .itemId(productCId)
                        .quantity(1)
                        .build()
        );
    }

    private void mockProductsMetadata() {
        when(petServiceClient.getProductById(productAId)).thenReturn(
                ProductDTO.builder().id(productAId).name("Product A").price(100.0).build()
        );
        when(petServiceClient.getProductById(productBId)).thenReturn(
                ProductDTO.builder().id(productBId).name("Product B").price(50.0).build()
        );
        when(petServiceClient.getProductById(productCId)).thenReturn(
                ProductDTO.builder().id(productCId).name("Product C").price(30.0).build()
        );
    }

    @Test
    @DisplayName("P0-Bug3: When 3rd item is out of stock, items 1 and 2 must be rolled back (compensating action) with exact quantities")
    void createOrder_partialStockFailure_triggersCompensatingRollback() {
        // Arrange
        mockProductsMetadata();
        List<OrderItem> items = createThreeItems();

        // Product A and B succeed, Product C fails
        doNothing().when(petServiceClient).reserveStock(eq(productAId), eq(2), any());
        doNothing().when(petServiceClient).reserveStock(eq(productBId), eq(5), any());
        doThrow(new InsufficientStockException("Product C is out of stock"))
                .when(petServiceClient).reserveStock(eq(productCId), eq(1), any());

        // Act & Assert
        assertThatThrownBy(() -> orderService.createOrder(userId, items, shippingDetail, null))
                .isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("Product C is out of stock");

        // Verify compensating rollback: Item 1 and 2 restored with exact quantities
        InOrder inOrder = inOrder(petServiceClient);
        inOrder.verify(petServiceClient).reserveStock(eq(productAId), eq(2), any());
        inOrder.verify(petServiceClient).reserveStock(eq(productBId), eq(5), any());
        inOrder.verify(petServiceClient).reserveStock(eq(productCId), eq(1), any());
        inOrder.verify(petServiceClient).restoreStock(productAId, 2);
        inOrder.verify(petServiceClient).restoreStock(productBId, 5);

        // Product C was never reserved, so it must NEVER be restored
        verify(petServiceClient, never()).restoreStock(eq(productCId), any());

        // Database and Kafka must NEVER be called
        verify(orderPersistenceService, never()).saveOrderAndRecordOutbox(any());
    }

    @Test
    @DisplayName("P0-Bug3: When database save fails, all 3 previously reserved items must be rolled back (compensating action)")
    void createOrder_databaseSaveFailure_triggersFullCompensatingRollback() {
        // Arrange
        mockProductsMetadata();
        List<OrderItem> items = createThreeItems();

        // All 3 items successfully reserved
        doNothing().when(petServiceClient).reserveStock(eq(productAId), eq(2), any());
        doNothing().when(petServiceClient).reserveStock(eq(productBId), eq(5), any());
        doNothing().when(petServiceClient).reserveStock(eq(productCId), eq(1), any());

        // Database persistence throws exception (e.g., DB error, constraint violation)
        when(orderPersistenceService.saveOrderAndRecordOutbox(any(Order.class)))
                .thenThrow(new DataIntegrityViolationException("Database constraint violation"));

        // Act & Assert
        assertThatThrownBy(() -> orderService.createOrder(userId, items, shippingDetail, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("Database constraint violation");

        // Verify full compensating rollback: all 3 items restored
        verify(petServiceClient).restoreStock(productAId, 2);
        verify(petServiceClient).restoreStock(productBId, 5);
        verify(petServiceClient).restoreStock(productCId, 1);

        // Outbox event must NEVER be published when order save fails
        verify(orderPublisher, never()).publishOrderCreated(any());
    }

    @Test
    @DisplayName("P0-Bug3: When all items succeed and DB persists, order is created and published without rollback")
    void createOrder_success_persistsAndPublishesWithoutRollback() {
        // Arrange
        mockProductsMetadata();
        List<OrderItem> items = createThreeItems();

        doNothing().when(petServiceClient).reserveStock(eq(productAId), eq(2), any());
        doNothing().when(petServiceClient).reserveStock(eq(productBId), eq(5), any());
        doNothing().when(petServiceClient).reserveStock(eq(productCId), eq(1), any());

        when(orderPersistenceService.saveOrderAndRecordOutbox(any(Order.class))).thenAnswer(invocation -> {
            Order orderArg = invocation.getArgument(0);
            return Order.builder()
                    .id(orderArg.getId())
                    .userId(orderArg.getUserId())
                    .items(orderArg.getItems())
                    .shippingDetail(orderArg.getShippingDetail())
                    .subtotalAmount(orderArg.getSubtotalAmount())
                    .totalAmount(orderArg.getTotalAmount())
                    .status(orderArg.getStatus())
                    .build();
        });

        // Act
        Order result = orderService.createOrder(userId, items, shippingDetail, null);

        // Assert
        assertThat(result).isNotNull();
        assertThat(result.getId()).isNotNull();
        assertThat(result.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);

        // Verify stock was reserved, no rollback occurred
        verify(petServiceClient).reserveStock(eq(productAId), eq(2), any());
        verify(petServiceClient).reserveStock(eq(productBId), eq(5), any());
        verify(petServiceClient).reserveStock(eq(productCId), eq(1), any());
        verify(petServiceClient, never()).restoreStock(any(), any());

        // Verify DB persistence with outbox recording occurred
        verify(orderPersistenceService).saveOrderAndRecordOutbox(any(Order.class));
    }

    @Test
    @DisplayName("Should successfully reserve both Product and Pet when creating mixed order")
    void createOrder_mixedPetAndProduct_reservesBoth() {
        UUID petId = UUID.randomUUID();
        when(petServiceClient.getProductById(productAId)).thenReturn(
                com.petstore.orderservice.api.dto.ProductDTO.builder().id(productAId).name("Collar").price(20.0).build()
        );
        when(petServiceClient.getPetById(petId)).thenReturn(
                com.petstore.orderservice.api.dto.PetDTO.builder().id(petId).name("Shiba Inu").price(800.0).build()
        );

        List<OrderItem> items = List.of(
                OrderItem.builder().itemType(ItemType.PRODUCT).itemId(productAId).quantity(1).build(),
                OrderItem.builder().itemType(ItemType.PET).itemId(petId).quantity(1).build()
        );

        doNothing().when(petServiceClient).reserveStock(eq(productAId), eq(1), any());
        doNothing().when(petServiceClient).reservePet(eq(petId), any());

        when(orderPersistenceService.saveOrderAndRecordOutbox(any(Order.class))).thenAnswer(invocation -> {
            Order orderArg = invocation.getArgument(0);
            return Order.builder()
                    .id(orderArg.getId())
                    .userId(orderArg.getUserId())
                    .items(orderArg.getItems())
                    .status(orderArg.getStatus())
                    .build();
        });

        Order result = orderService.createOrder(userId, items, shippingDetail, null);

        assertThat(result).isNotNull();
        verify(petServiceClient).reserveStock(eq(productAId), eq(1), any());
        verify(petServiceClient).reservePet(eq(petId), any());
        verify(petServiceClient, never()).restoreStock(any(), any());
        verify(petServiceClient, never()).restorePet(any());
    }

    @Test
    @DisplayName("Should rollback reserved Product when subsequent Pet reservation fails")
    void createOrder_petReservationFails_rollsBackPreviousProduct() {
        UUID petId = UUID.randomUUID();
        when(petServiceClient.getProductById(productAId)).thenReturn(
                com.petstore.orderservice.api.dto.ProductDTO.builder().id(productAId).name("Collar").price(20.0).build()
        );
        when(petServiceClient.getPetById(petId)).thenReturn(
                com.petstore.orderservice.api.dto.PetDTO.builder().id(petId).name("Shiba Inu").price(800.0).build()
        );

        List<OrderItem> items = List.of(
                OrderItem.builder().itemType(ItemType.PRODUCT).itemId(productAId).quantity(1).build(),
                OrderItem.builder().itemType(ItemType.PET).itemId(petId).quantity(1).build()
        );

        doNothing().when(petServiceClient).reserveStock(eq(productAId), eq(1), any());
        doThrow(new com.petstore.orderservice.exception.PetNotAvailableException("Pet is not available"))
                .when(petServiceClient).reservePet(eq(petId), any());

        assertThatThrownBy(() -> orderService.createOrder(userId, items, shippingDetail, null))
                .isInstanceOf(com.petstore.orderservice.exception.PetNotAvailableException.class)
                .hasMessageContaining("Pet is not available");

        // Verify product was rolled back
        verify(petServiceClient).restoreStock(productAId, 1);
        // Verify pet was not restored because it was never successfully reserved
        verify(petServiceClient, never()).restorePet(petId);
    }

    @Test
    @DisplayName("Should transition order to MANUAL_REFUND_NEEDED when payment succeeds for CANCELLED order")
    void updateOrderStatusFromPayment_orderCancelled_transitionsToManualRefundNeeded() throws InterruptedException {
        UUID orderId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        Order cancelledOrder = Order.builder()
                .id(orderId)
                .status(OrderStatus.CANCELLED)
                .build();

        org.redisson.api.RLock rLock = org.mockito.Mockito.mock(org.redisson.api.RLock.class);
        when(redissonClient.getLock("order:lock:" + orderId)).thenReturn(rLock);
        when(rLock.tryLock(anyLong(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        when(rLock.isHeldByCurrentThread()).thenReturn(true);

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(cancelledOrder));

        org.springframework.test.util.ReflectionTestUtils.setField(orderService, "paymentConsumerName", "order-service-group");
        org.springframework.test.util.ReflectionTestUtils.setField(orderService, "paymentSucceededTopic", "payment.succeeded");

        orderService.updateOrderStatusFromPayment(orderId, OrderStatus.CONFIRM, eventId);

        assertEquals(OrderStatus.MANUAL_REFUND_NEEDED, cancelledOrder.getStatus());
        verify(orderRepository).save(cancelledOrder);
        verify(orderPublisher, never()).publishOrderConfirmed(any());
        verify(processedEventRepository).save(any());
    }
}

