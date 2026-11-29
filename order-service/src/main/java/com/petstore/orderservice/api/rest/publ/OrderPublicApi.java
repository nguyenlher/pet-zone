package com.petstore.orderservice.api.rest.publ;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import com.petstore.orderservice.api.dto.UserDTO;
import com.petstore.orderservice.api.dto.request.CancelOrderRequest;
import com.petstore.orderservice.api.dto.request.CreateOrderRequest;
import com.petstore.orderservice.api.dto.request.UpdateOrderStatusRequest;
import com.petstore.orderservice.api.dto.response.CancelOrderResponse;
import com.petstore.orderservice.api.dto.response.CreateOrderResponse;
import com.petstore.orderservice.api.dto.response.MessageResponse;
import com.petstore.orderservice.api.dto.response.OrderItemResponse;
import com.petstore.orderservice.api.dto.response.ShippingDetailResponse;
import com.petstore.orderservice.domain.model.Order;
import com.petstore.orderservice.domain.model.OrderItem;
import com.petstore.orderservice.domain.model.OrderShippingDetail;
import com.petstore.orderservice.domain.service.OrderService;
import com.petstore.orderservice.domain.client.PaymentClient;
import com.petstore.orderservice.domain.client.UserClient;
import com.petstore.orderservice.domain.client.UserClient.UserInfo;
import com.petstore.orderservice.utils.apipaths.OrderApiPath;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Order Controller
 * Handles both user and admin order operations
 */
@Slf4j
@RestController
@RequestMapping(OrderApiPath.ORDER_BASE)
@RequiredArgsConstructor
public class OrderPublicApi {

    private final OrderService orderService;
    private final PaymentClient paymentClient;
    private final UserClient userClient;

    // ==================== USER ENDPOINTS ====================

    @PostMapping(OrderApiPath.ORDER_CREATE)
    public ResponseEntity<CreateOrderResponse> createOrder(
            @Valid @RequestBody CreateOrderRequest request,
            HttpServletRequest httpRequest) {
        List<OrderItem> items = request.getItems().stream()
                .map(item -> OrderItem.builder()
                        .itemType(item.getItemType())
                        .itemId(item.getItemId())
                        .quantity(item.getQuantity())
                        .build())
                .collect(Collectors.toList());

        OrderShippingDetail shippingDetail = null;
        if (request.getShipping() != null) {
            shippingDetail = OrderShippingDetail.builder()
                    .name(request.getShipping().getName())
                    .phone(request.getShipping().getPhone())
                    .address(request.getShipping().getAddress())
                    .city(request.getShipping().getCity())
                    .paymentMethod(request.getShipping().getPaymentMethod())
                    .build();
        }

        // Extract internal userId if user is authenticated; otherwise null for guest
        UUID userId = request.getUserId();
        String authHeader = httpRequest.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            UUID resolvedUserId = userClient.getInternalUserIdFromBearer(authHeader);
            if (resolvedUserId != null) {
                userId = resolvedUserId;
            }
        }

        Order order = orderService.createOrder(userId, items, shippingDetail, request.getDiscountCode());

        CreateOrderResponse response = toCreateOrderResponse(order);
        
        // Nếu là thanh toán trực tuyến (VNPay / SePay), lấy payment URL từ payment service
        if (order.getStatus() == com.petstore.orderservice.domain.model.enums.OrderStatus.PENDING_PAYMENT) {
            try {
                String method = shippingDetail.getPaymentMethod().trim().toUpperCase();
                com.petstore.orderservice.api.dto.response.PaymentResponse paymentResponse =
                    paymentClient.createPayment(order.getId(), method);
                response.setPaymentUrl(paymentResponse.getPaymentUrl());
            } catch (Exception e) {
                // Log error nhưng vẫn trả về order, frontend có thể retry
                log.error("Failed to create payment URL for order: {}", order.getId(), e);
            }
        }

        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<CreateOrderResponse> getOrderById(@PathVariable UUID id) {
        Order order = orderService.getOrderById(id);
        if (order == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(toCreateOrderResponse(order));
    }

    @PostMapping(OrderApiPath.ORDER_CANCEL)
    public ResponseEntity<CancelOrderResponse> cancelOrder(@Valid @RequestBody CancelOrderRequest request) {
        Order order = orderService.cancelOrder(request.getOrderId(), request.getReason());

        CancelOrderResponse response = CancelOrderResponse.builder()
                .orderId(order.getId())
                .orderStatus(order.getStatus())
                .updatedAt(order.getUpdatedAt())
                .message("Order cancelled successfully")
                .build();

        return ResponseEntity.ok(response);
    }

    @GetMapping("/user")
    public ResponseEntity<Page<CreateOrderResponse>> getUserOrders(
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest request,
            Pageable pageable) {
        if (jwt == null) {
            return org.springframework.http.ResponseEntity.status(401).build();
        }
        String authHeader = request.getHeader("Authorization");
        java.util.UUID userId = userClient.getInternalUserIdFromBearer(authHeader);
        if (userId == null) {
            log.warn("Could not resolve internal user id for Keycloak subject: {}", jwt.getSubject());
            return org.springframework.http.ResponseEntity.status(401).build();
        }
        Page<Order> orders = orderService.getUserOrders(userId, pageable);
        return ResponseEntity.ok(orders.map(this::toCreateOrderResponse));
    }

    // ==================== ADMIN ENDPOINTS ====================

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping
    public ResponseEntity<Page<CreateOrderResponse>> getAllOrders(Pageable pageable) {
        log.info("Admin API: Getting all orders");
        Page<Order> orders = orderService.getAllOrders(pageable);
        Map<UUID, UserDTO> userCache = new HashMap<>();
        Page<CreateOrderResponse> response = orders.map(order -> {
            CreateOrderResponse orderResponse = toCreateOrderResponse(order);
            // Fetch user information with cache to prevent repeated calls
            if (order.getUserId() != null) {
                try {
                    UserDTO user = userCache.computeIfAbsent(order.getUserId(), idKey -> toUserDTO(userClient.getUserById(idKey)));
                    orderResponse.setUser(user);
                } catch (Exception e) {
                    log.warn("Failed to fetch user info for order: {}, userId: {}", order.getId(), order.getUserId(), e);
                }
            }
            return orderResponse;
        });
        return ResponseEntity.ok(response);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/{id}/status")
    public ResponseEntity<CreateOrderResponse> updateOrderStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateOrderStatusRequest request) {
        log.info("Admin API: Updating order status - orderId: {}, newStatus: {}", id, request.getStatus());
        Order order = orderService.updateOrderStatus(id, request.getStatus());
        CreateOrderResponse response = toCreateOrderResponse(order);
        if (order.getUserId() != null) {
            try {
                UserInfo user = userClient.getUserById(order.getUserId());
                response.setUser(toUserDTO(user));
            } catch (Exception e) {
                log.warn("Failed to fetch user info for order: {}", order.getId(), e);
            }
        }
        return ResponseEntity.ok(response);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<MessageResponse> deleteOrder(@PathVariable UUID id) {
        log.info("Admin API: Deleting order - orderId: {}", id);
        try {
            orderService.deleteOrder(id);
            return ResponseEntity.ok(MessageResponse.builder()
                    .message("Order deleted successfully")
                    .success(true)
                    .build());
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(MessageResponse.builder()
                    .message(e.getMessage())
                    .success(false)
                    .build());
        }
    }

    private CreateOrderResponse toCreateOrderResponse(Order order) {
        List<OrderItemResponse> itemResponses = order.getItems().stream()
                .map(item -> OrderItemResponse.builder()
                        .itemType(item.getItemType())
                        .id(item.getItemId())
                        .name(item.getItemName())
                        .quantity(item.getQuantity())
                        .price(item.getUnitPrice())
                        .subtotalPrice(item.getSubtotalAmount())
                        .build())
                .collect(Collectors.toList());

        ShippingDetailResponse shippingResponse = null;
        if (order.getShippingDetail() != null) {
            shippingResponse = ShippingDetailResponse.builder()
                    .name(order.getShippingDetail().getName())
                    .phone(order.getShippingDetail().getPhone())
                    .address(order.getShippingDetail().getAddress())
                    .city(order.getShippingDetail().getCity())
                    .paymentMethod(order.getShippingDetail().getPaymentMethod())
                    .build();
        }

        return CreateOrderResponse.builder()
                .orderId(order.getId())
                .userId(order.getUserId())
                .subtotalAmount(order.getSubtotalAmount())
                .discountAmount(order.getDiscountAmount())
                .shippingFee(order.getShippingFee())
                .totalAmount(order.getTotalAmount())
                .orderStatus(order.getStatus())
                .items(itemResponses)
                .shipping(shippingResponse)
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .build();
    }

    private UserDTO toUserDTO(UserInfo userInfo) {
        if (userInfo == null) {
            return null;
        }
        return UserDTO.builder()
                .id(userInfo.id())
                .email(userInfo.email())
                .firstName(userInfo.firstName())
                .lastName(userInfo.lastName())
                .avatarUrl(userInfo.avatarUrl())
                .build();
    }
}
