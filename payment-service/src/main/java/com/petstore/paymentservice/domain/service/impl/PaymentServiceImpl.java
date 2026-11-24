package com.petstore.paymentservice.domain.service.impl;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.petstore.paymentservice.domain.client.OrderClient;
import com.petstore.paymentservice.domain.client.OrderClient.OrderInfo;
import com.petstore.paymentservice.domain.gateway.PaymentGateway;
import com.petstore.paymentservice.domain.gateway.PaymentGatewayRegistry;
import com.petstore.paymentservice.domain.model.Payment;
import com.petstore.paymentservice.domain.model.command.PaymentInitCommand;
import com.petstore.paymentservice.domain.model.command.PaymentInitResult;
import com.petstore.paymentservice.domain.model.command.PaymentReturnCommand;
import com.petstore.paymentservice.domain.model.command.PaymentReturnResult;
import com.petstore.paymentservice.domain.model.enums.PaymentMethod;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;
import com.petstore.paymentservice.domain.repository.PaymentRepository;
import com.petstore.paymentservice.domain.service.PaymentRoutingService;
import com.petstore.paymentservice.domain.service.PaymentService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRoutingService routingService;
    private final PaymentGatewayRegistry gatewayRegistry;
    private final PaymentRepository paymentRepository;
    private final OrderClient orderClient;

    @Override
    public PaymentResult createPayment(UUID orderId, PaymentMethod method, String ipAddress) {
        log.info("PaymentService.createPayment: orderId={}, method={}", orderId, method);
        OrderInfo order = orderClient.getOrder(orderId);

        PaymentInitCommand command = PaymentInitCommand.builder()
                .orderId(orderId)
                .userId(order.userId())
                .gatewayCode(method.name().toLowerCase())
                .amount(BigDecimal.valueOf(order.totalAmount()))
                .currency("VND")
                .clientIp(ipAddress)
                .build();

        PaymentInitResult initResult = routingService.initPayment(command);
        return new PaymentResult(initResult.getPaymentId(), orderId, initResult.getPaymentUrl(),
                initResult.getStatus());
    }

    @Override
    public CallbackResult handleCallback(PaymentMethod method, Map<String, String> params) {
        return handleReturnInternal(method, params);
    }

    @Override
    public CallbackResult handleIpn(PaymentMethod method, Map<String, String> params) {
        return handleReturnInternal(method, params);
    }

    @Override
    public Optional<Payment> getPaymentByOrderId(UUID orderId) {
        log.info("Checking payment status for orderId: {}", orderId);
        return paymentRepository.findByOrderId(orderId);
    }

    private CallbackResult handleReturnInternal(PaymentMethod method, Map<String, String> params) {
        try {
            PaymentGateway gateway = gatewayRegistry.getGateway(method.name().toLowerCase());
            PaymentReturnResult result = gateway.handleReturn(PaymentReturnCommand.builder()
                    .gatewayCode(method.name().toLowerCase())
                    .queryParams(params)
                    .build());

            PaymentStatus status = result.isSignatureValid() && "00".equals(result.getResponseCode())
                    ? PaymentStatus.SUCCESS
                    : PaymentStatus.FAILED;

            return new CallbackResult(
                    result.getResponseCode(),
                    result.getMessage(),
                    result.getTransactionId(),
                    status.name(),
                    result.isSignatureValid(),
                    result.getOrderId());
        } catch (Exception e) {
            log.error("Error handling return callback for method: {}", method, e);
            return new CallbackResult("99", e.getMessage(), null, PaymentStatus.FAILED.name(), false, null);
        }
    }
}
