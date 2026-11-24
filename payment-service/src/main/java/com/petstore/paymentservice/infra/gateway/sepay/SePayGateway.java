package com.petstore.paymentservice.infra.gateway.sepay;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petstore.paymentservice.api.dto.request.SePayWebhookRequest;
import com.petstore.paymentservice.domain.gateway.PaymentGateway;
import com.petstore.paymentservice.domain.gateway.QueryableGateway;
import com.petstore.paymentservice.domain.model.command.NormalizedPaymentEvent;
import com.petstore.paymentservice.domain.model.command.PaymentInitCommand;
import com.petstore.paymentservice.domain.model.command.PaymentInitResult;
import com.petstore.paymentservice.domain.model.command.PaymentQueryCommand;
import com.petstore.paymentservice.domain.model.command.PaymentQueryResult;
import com.petstore.paymentservice.domain.model.command.PaymentReturnCommand;
import com.petstore.paymentservice.domain.model.command.PaymentReturnResult;
import com.petstore.paymentservice.domain.model.command.PaymentWebhookCommand;
import com.petstore.paymentservice.domain.model.command.WebhookAck;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;
import com.petstore.paymentservice.utils.properties.SePayProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class SePayGateway implements PaymentGateway, QueryableGateway {

    public static final String GATEWAY_CODE = "sepay";

    private final SePayProperties sePayProperties;
    private final ObjectMapper objectMapper;

    @Override
    public String getGatewayCode() {
        return GATEWAY_CODE;
    }

    @Override
    public PaymentInitResult initPayment(PaymentInitCommand command) {
        String txnRef = sePayProperties.getContentPrefix() +
                command.getOrderId().toString().replace("-", "").substring(0, 8).toUpperCase();

        String qrUrl = buildQrUrl(command.getAmount(), txnRef);

        return PaymentInitResult.builder()
                .transactionId(txnRef)
                .paymentUrl(qrUrl)
                .displayType("EMBEDDED_QR")
                .status(PaymentStatus.PENDING)
                .build();
    }

    @Override
    public NormalizedPaymentEvent parseAndVerifyWebhook(PaymentWebhookCommand command) {
        // 1. Xác thực API Key
        validateApiKey(command.getHeaders());

        // 2. Parse JSON
        SePayWebhookRequest request;
        try {
            request = objectMapper.readValue(command.getRawPayload(), SePayWebhookRequest.class);
        } catch (Exception e) {
            log.error("Failed to parse SePay webhook payload: {}", command.getRawPayload(), e);
            throw new IllegalArgumentException("Invalid SePay payload format", e);
        }

        String eventId = String.valueOf(request.getId());

        // 3. Kiểm tra transferType
        if (!"in".equalsIgnoreCase(request.getTransferType())) {
            log.info("Ignoring SePay transaction because transferType is {}", request.getTransferType());
            return NormalizedPaymentEvent.builder()
                    .gatewayCode(GATEWAY_CODE)
                    .eventId(eventId)
                    .eventType("IGNORED_TRANSFER_TYPE")
                    .amount(BigDecimal.ZERO)
                    .status(PaymentStatus.PENDING)
                    .rawMessage("Ignored transferType=" + request.getTransferType())
                    .build();
        }

        // 4. Trích xuất mã giao dịch (ví dụ: PZ89A1B2C3) từ nội dung
        String txnRef = extractTxnRef(request.getContent());
        BigDecimal transferAmount = request.getTransferAmount() != null
                ? BigDecimal.valueOf(request.getTransferAmount()).setScale(0, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        return NormalizedPaymentEvent.builder()
                .gatewayCode(GATEWAY_CODE)
                .eventId(eventId)
                .eventType("PAYMENT_SUCCESS")
                .transactionId(txnRef)
                .amount(transferAmount)
                .currency("VND")
                .status(PaymentStatus.SUCCESS)
                .rawMessage("SePay transaction id=" + eventId)
                .metadata(Map.of(
                        "gateway", request.getGateway() != null ? request.getGateway() : "",
                        "accountNumber", request.getAccountNumber() != null ? request.getAccountNumber() : "",
                        "referenceCode", request.getReferenceCode() != null ? request.getReferenceCode() : ""
                ))
                .build();
    }

    @Override
    public WebhookAck buildWebhookAck(NormalizedPaymentEvent event) {
        return WebhookAck.builder()
                .httpStatus(200)
                .responseBody(Map.of("success", true, "message", "SePay webhook processed"))
                .contentType("application/json")
                .build();
    }

    @Override
    public PaymentReturnResult handleReturn(PaymentReturnCommand command) {
        return PaymentReturnResult.builder()
                .signatureValid(true)
                .responseCode("00")
                .message("SePay uses In-App VietQR Webhook")
                .build();
    }

    @Override
    public PaymentQueryResult queryTransaction(PaymentQueryCommand command) {
        return PaymentQueryResult.builder()
                .transactionId(command.getTransactionId())
                .gatewayTransactionId(command.getGatewayTransactionId())
                .status(PaymentStatus.PENDING)
                .amount(BigDecimal.ZERO)
                .rawMessage("SePay active query")
                .build();
    }

    private void validateApiKey(Map<String, String> headers) {
        if (sePayProperties.getApiKey() == null || sePayProperties.getApiKey().isBlank()) {
            return;
        }
        String expectedKey = sePayProperties.getApiKey().trim();
        String authHeader = null;
        if (headers != null) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                if ("authorization".equalsIgnoreCase(entry.getKey())) {
                    authHeader = entry.getValue();
                    break;
                }
            }
        }
        if (authHeader == null || !authHeader.contains(expectedKey)) {
            log.error("Unauthorized SePay Webhook call! Provided header: {}", authHeader);
            throw new SecurityException("Invalid SePay API Key");
        }
    }

    private String buildQrUrl(BigDecimal amount, String content) {
        long roundedAmount = amount != null ? amount.setScale(0, RoundingMode.HALF_UP).longValue() : 0L;
        String encodedContent = URLEncoder.encode(content, StandardCharsets.UTF_8);
        return String.format("%s?acc=%s&bank=%s&amount=%d&des=%s&template=%s",
                sePayProperties.getQrBaseUrl(),
                sePayProperties.getAccountNumber(),
                sePayProperties.getBankCode(),
                roundedAmount,
                encodedContent,
                sePayProperties.getQrTemplate()
        );
    }

    private String extractTxnRef(String content) {
        if (content == null) return null;
        String prefix = sePayProperties.getContentPrefix();
        Pattern pattern = Pattern.compile("(?i)" + Pattern.quote(prefix) + "([A-Z0-9]{8})");
        Matcher matcher = pattern.matcher(content);
        if (matcher.find()) {
            return matcher.group(0).toUpperCase();
        }
        if (content.toUpperCase().contains(prefix.toUpperCase())) {
            int index = content.toUpperCase().indexOf(prefix.toUpperCase());
            int end = Math.min(index + prefix.length() + 8, content.length());
            return content.substring(index, end).toUpperCase();
        }
        return null;
    }
}

