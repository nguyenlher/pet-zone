package com.petstore.paymentservice.api.rest.publ;

import java.util.Map;
import java.util.Optional;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.petstore.paymentservice.api.dto.response.PaymentCallbackResponse;
import com.petstore.paymentservice.domain.gateway.PaymentGateway;
import com.petstore.paymentservice.domain.gateway.PaymentGatewayRegistry;
import com.petstore.paymentservice.domain.gateway.QueryableGateway;
import com.petstore.paymentservice.domain.model.Payment;
import com.petstore.paymentservice.domain.model.command.PaymentQueryCommand;
import com.petstore.paymentservice.domain.model.command.PaymentQueryResult;
import com.petstore.paymentservice.domain.model.command.PaymentReturnCommand;
import com.petstore.paymentservice.domain.model.command.PaymentReturnResult;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;
import com.petstore.paymentservice.domain.repository.PaymentRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/public/payments")
@RequiredArgsConstructor
@Slf4j
public class PaymentReturnCallbackPublicApi {

    private final PaymentGatewayRegistry gatewayRegistry;
    private final PaymentRepository paymentRepository;

    @GetMapping("/callback/{gateway}")
    public ResponseEntity<PaymentCallbackResponse> handleReturn(
            @PathVariable("gateway") String gatewayCode,
            @RequestParam Map<String, String> queryParams) {

        log.info("Client browser Return URL redirect received for [{}]: {}", gatewayCode, queryParams);

        PaymentGateway gateway;
        try {
            gateway = gatewayRegistry.getGateway(gatewayCode.toLowerCase());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }

        PaymentReturnCommand command = PaymentReturnCommand.builder()
                .gatewayCode(gatewayCode.toLowerCase())
                .queryParams(queryParams)
                .build();

        PaymentReturnResult returnResult = gateway.handleReturn(command);
        if (!returnResult.isSignatureValid()) {
            return ResponseEntity.badRequest().body(PaymentCallbackResponse.builder()
                    .code("97")
                    .message("Invalid Checksum")
                    .success(false)
                    .build());
        }

        // Tra cứu Payment hiện tại trong DB
        Optional<Payment> paymentOpt = Optional.empty();
        if (returnResult.getTransactionId() != null) {
            paymentOpt = paymentRepository.findByTransactionId(returnResult.getTransactionId());
        }

        PaymentStatus status = PaymentStatus.PENDING;
        if (paymentOpt.isPresent()) {
            status = paymentOpt.get().getStatus();
        } else if (gateway instanceof QueryableGateway queryable && returnResult.getTransactionId() != null) {
            // Tra cứu trạng thái từ gateway
            PaymentQueryResult queryResult = queryable.queryTransaction(PaymentQueryCommand.builder()
                    .transactionId(returnResult.getTransactionId())
                    .build());
            status = queryResult.getStatus();
        }

        boolean isSuccess = status == PaymentStatus.SUCCESS || "00".equals(returnResult.getResponseCode());

        return ResponseEntity.ok(PaymentCallbackResponse.builder()
                .code(returnResult.getResponseCode())
                .message(returnResult.getMessage())
                .transactionId(returnResult.getTransactionId())
                .status(status.name())
                .success(isSuccess)
                .orderId(paymentOpt.map(Payment::getOrderId).orElse(returnResult.getOrderId()))
                .build());
    }
}

