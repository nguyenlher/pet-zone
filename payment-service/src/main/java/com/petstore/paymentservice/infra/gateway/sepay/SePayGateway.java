package com.petstore.paymentservice.infra.gateway.sepay;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petstore.paymentservice.api.dto.request.SePayWebhookRequest;
import com.petstore.paymentservice.domain.gateway.PaymentGateway;
import com.petstore.paymentservice.domain.gateway.model.NormalizedPaymentEvent;
import com.petstore.paymentservice.domain.gateway.model.PaymentInitCommand;
import com.petstore.paymentservice.domain.gateway.model.PaymentInitResult;
import com.petstore.paymentservice.domain.gateway.model.PaymentReturnResult;
import com.petstore.paymentservice.domain.gateway.model.PaymentWebhookCommand;
import com.petstore.paymentservice.domain.gateway.model.WebhookAck;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;
import com.petstore.paymentservice.utils.properties.SePayProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class SePayGateway implements PaymentGateway {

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
                command.orderId().toString().replace("-", "").substring(0, 8).toUpperCase();

        String qrUrl = buildQrUrl(command.amount(), txnRef);

        return PaymentInitResult.builder()
                .transactionId(txnRef)
                .paymentUrl(qrUrl)
                .displayType("EMBEDDED_QR")
                .status(PaymentStatus.PENDING)
                .build();
    }

    @Override
    public NormalizedPaymentEvent parseAndVerifyWebhook(PaymentWebhookCommand command) {
        // 1. Xác thực Webhook bằng HMAC-SHA256
        verifyWebhookAuth(command);

        // 2. Parse JSON
        SePayWebhookRequest request;
        try {
            request = objectMapper.readValue(command.rawPayload(), SePayWebhookRequest.class);
        } catch (Exception e) {
            log.error("Failed to parse SePay webhook payload: {}", command.rawPayload(), e);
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
    public PaymentReturnResult handleReturn(Map<String, String> queryParams) {
        return PaymentReturnResult.builder()
                .signatureValid(true)
                .responseCode("00")
                .message("SePay uses In-App VietQR Webhook")
                .build();
    }

    private static final long WEBHOOK_TIMESTAMP_TOLERANCE_SECONDS = 300L;

    private void verifyWebhookAuth(PaymentWebhookCommand command) {
        String webhookSecret = sePayProperties.getWebhookSecret();
        if (webhookSecret == null || webhookSecret.isBlank()) {
            return;
        }
        verifyHmacSha256(command.headers(), command.rawPayload(), webhookSecret.trim());
    }

    private void verifyHmacSha256(Map<String, String> headers, String rawPayload, String secretKey) {
        String signatureHeader = getHeaderIgnoreCase(headers, "x-sepay-signature");
        String timestampHeader = getHeaderIgnoreCase(headers, "x-sepay-timestamp");

        if (signatureHeader == null || !signatureHeader.startsWith("sha256=") || timestampHeader == null) {
            log.error("Missing SePay HMAC headers: signature={}, timestamp={}", signatureHeader, timestampHeader);
            throw new SecurityException("Missing SePay HMAC signature headers");
        }

        long timestamp;
        try {
            timestamp = Long.parseLong(timestampHeader.trim());
        } catch (NumberFormatException e) {
            throw new SecurityException("Invalid SePay timestamp header", e);
        }

        if (Math.abs(Instant.now().getEpochSecond() - timestamp) > WEBHOOK_TIMESTAMP_TOLERANCE_SECONDS) {
            log.warn("SePay webhook timestamp expired: {}", timestamp);
            throw new SecurityException("SePay webhook timestamp expired");
        }

        String receivedHash = signatureHeader.substring("sha256=".length()).trim().toLowerCase();
        String dataToSign = timestampHeader.trim() + "." + (rawPayload != null ? rawPayload : "");
        String computedHash = hmacSha256Hex(secretKey, dataToSign);

        if (!MessageDigest.isEqual(computedHash.getBytes(StandardCharsets.UTF_8), receivedHash.getBytes(StandardCharsets.UTF_8))) {
            log.error("SePay HMAC-SHA256 signature verification failed");
            throw new SecurityException("Invalid SePay HMAC signature");
        }
    }

    private String hmacSha256Hex(String secretKey, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] rawHmac = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(rawHmac);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256", e);
        }
    }

    private String getHeaderIgnoreCase(Map<String, String> headers, String targetName) {
        if (headers == null) {
            return null;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (targetName.equalsIgnoreCase(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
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

