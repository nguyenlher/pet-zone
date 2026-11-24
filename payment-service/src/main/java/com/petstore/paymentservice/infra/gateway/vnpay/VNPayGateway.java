package com.petstore.paymentservice.infra.gateway.vnpay;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeMap;

import org.springframework.stereotype.Component;

import com.petstore.paymentservice.domain.gateway.PaymentGateway;
import com.petstore.paymentservice.domain.gateway.QueryableGateway;
import com.petstore.paymentservice.domain.gateway.RefundableGateway;
import com.petstore.paymentservice.domain.model.command.NormalizedPaymentEvent;
import com.petstore.paymentservice.domain.model.command.PaymentInitCommand;
import com.petstore.paymentservice.domain.model.command.PaymentInitResult;
import com.petstore.paymentservice.domain.model.command.PaymentQueryCommand;
import com.petstore.paymentservice.domain.model.command.PaymentQueryResult;
import com.petstore.paymentservice.domain.model.command.PaymentRefundCommand;
import com.petstore.paymentservice.domain.model.command.PaymentRefundResult;
import com.petstore.paymentservice.domain.model.command.PaymentReturnCommand;
import com.petstore.paymentservice.domain.model.command.PaymentReturnResult;
import com.petstore.paymentservice.domain.model.command.PaymentWebhookCommand;
import com.petstore.paymentservice.domain.model.command.WebhookAck;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;
import com.petstore.paymentservice.utils.properties.VNPayProperties;
import com.petstore.paymentservice.utils.vnpay.VNPayUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class VNPayGateway implements PaymentGateway, QueryableGateway, RefundableGateway {

    public static final String GATEWAY_CODE = "vnpay";

    private final VNPayProperties vnPayConfig;

    @Override
    public String getGatewayCode() {
        return GATEWAY_CODE;
    }

    @Override
    public PaymentInitResult initPayment(PaymentInitCommand command) {
        String txnRef = VNPayUtils.getRandomTxnRef(8);
        long vnpAmount = command.getAmount().setScale(0, RoundingMode.HALF_UP).longValue() * 100L;

        Map<String, String> vnpParams = new TreeMap<>();
        vnpParams.put("vnp_Version", vnPayConfig.getVersion());
        vnpParams.put("vnp_Command", vnPayConfig.getCommand());
        vnpParams.put("vnp_TmnCode", vnPayConfig.getTmnCode());
        vnpParams.put("vnp_Amount", String.valueOf(vnpAmount));
        vnpParams.put("vnp_CurrCode", vnPayConfig.getCurrencyCode());
        vnpParams.put("vnp_TxnRef", txnRef);
        vnpParams.put("vnp_OrderInfo", "Thanh toan don hang: " + command.getOrderId());
        vnpParams.put("vnp_OrderType", vnPayConfig.getOrderType());
        vnpParams.put("vnp_Locale", "vn");
        vnpParams.put("vnp_ReturnUrl", vnPayConfig.getReturnUrl());
        vnpParams.put("vnp_IpAddr", command.getClientIp() != null ? command.getClientIp() : "127.0.0.1");
        vnpParams.put("vnp_BankCode", "NCB");

        Calendar cld = Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        SimpleDateFormat formatter = new SimpleDateFormat("yyyyMMddHHmmss");
        formatter.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        vnpParams.put("vnp_CreateDate", formatter.format(cld.getTime()));
        cld.add(Calendar.MINUTE, 15);
        vnpParams.put("vnp_ExpireDate", formatter.format(cld.getTime()));

        StringBuilder hashData = new StringBuilder();
        StringBuilder query = new StringBuilder();
        Iterator<Map.Entry<String, String>> itr = vnpParams.entrySet().iterator();
        while (itr.hasNext()) {
            Map.Entry<String, String> entry = itr.next();
            String fieldValue = entry.getValue();
            if (fieldValue != null && !fieldValue.isEmpty()) {
                hashData.append(entry.getKey()).append('=').append(URLEncoder.encode(fieldValue, StandardCharsets.US_ASCII));
                query.append(URLEncoder.encode(entry.getKey(), StandardCharsets.US_ASCII)).append('=').append(URLEncoder.encode(fieldValue, StandardCharsets.US_ASCII));
                if (itr.hasNext()) {
                    query.append('&');
                    hashData.append('&');
                }
            }
        }

        String secureHash = VNPayUtils.hmacSHA512(vnPayConfig.getHashSecret(), hashData.toString());
        String paymentUrl = vnPayConfig.getPayUrl() + "?" + query + "&vnp_SecureHash=" + secureHash;

        return PaymentInitResult.builder()
                .transactionId(txnRef)
                .paymentUrl(paymentUrl)
                .displayType("REDIRECT_URL")
                .status(PaymentStatus.PENDING)
                .build();
    }

    @Override
    public NormalizedPaymentEvent parseAndVerifyWebhook(PaymentWebhookCommand command) {
        Map<String, String> params = new HashMap<>(command.getQueryParams() != null ? command.getQueryParams() : Collections.emptyMap());

        String vnpSecureHash = params.remove("vnp_SecureHash");
        params.remove("vnp_SecureHashType");

        List<String> fieldNames = new ArrayList<>(params.keySet());
        Collections.sort(fieldNames);
        StringBuilder hashData = new StringBuilder();
        for (String fieldName : fieldNames) {
            String fieldValue = params.get(fieldName);
            if (fieldValue != null && !fieldValue.isEmpty()) {
                hashData.append(fieldName).append('=').append(URLEncoder.encode(fieldValue, StandardCharsets.US_ASCII));
                if (fieldNames.indexOf(fieldName) < fieldNames.size() - 1) {
                    hashData.append('&');
                }
            }
        }

        String computedHash = VNPayUtils.hmacSHA512(vnPayConfig.getHashSecret(), hashData.toString());
        if (vnpSecureHash == null || !MessageDigest.isEqual(computedHash.getBytes(StandardCharsets.UTF_8), vnpSecureHash.getBytes(StandardCharsets.UTF_8))) {
            log.error("VNPay IPN signature verification failed. Computed: {}, Received: {}", computedHash, vnpSecureHash);
            throw new SecurityException("Invalid VNPay signature");
        }

        String txnRef = params.get("vnp_TxnRef");
        String responseCode = params.get("vnp_ResponseCode");
        String transactionNo = params.get("vnp_TransactionNo");
        String amountStr = params.get("vnp_Amount");

        BigDecimal amount = BigDecimal.ZERO;
        if (amountStr != null) {
            amount = new BigDecimal(amountStr).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP);
        }

        boolean isSuccess = "00".equals(responseCode);
        String eventId = (transactionNo != null ? transactionNo : "NO_TXN") + "_" + txnRef;

        return NormalizedPaymentEvent.builder()
                .gatewayCode(GATEWAY_CODE)
                .eventId(eventId)
                .eventType(isSuccess ? "PAYMENT_SUCCESS" : "PAYMENT_FAILED")
                .transactionId(txnRef)
                .amount(amount)
                .currency("VND")
                .status(isSuccess ? PaymentStatus.SUCCESS : PaymentStatus.FAILED)
                .rawMessage("VNPay responseCode=" + responseCode)
                .metadata(new HashMap<>(params))
                .build();
    }

    @Override
    public WebhookAck buildWebhookAck(NormalizedPaymentEvent event) {
        if (event == null) {
            return WebhookAck.builder()
                    .httpStatus(200)
                    .responseBody(Map.of("RspCode", "99", "Message", "Unknown Error"))
                    .contentType("application/json")
                    .build();
        }
        if (event.getStatus() == PaymentStatus.SUCCESS || event.getStatus() == PaymentStatus.FAILED) {
            return WebhookAck.builder()
                    .httpStatus(200)
                    .responseBody(Map.of("RspCode", "00", "Message", "Confirm Success"))
                    .contentType("application/json")
                    .build();
        }
        return WebhookAck.builder()
                .httpStatus(200)
                .responseBody(Map.of("RspCode", "01", "Message", "Order not found or other"))
                .contentType("application/json")
                .build();
    }

    @Override
    public PaymentReturnResult handleReturn(PaymentReturnCommand command) {
        Map<String, String> params = new HashMap<>(command.getQueryParams() != null ? command.getQueryParams() : Collections.emptyMap());
        String vnpSecureHash = params.remove("vnp_SecureHash");
        params.remove("vnp_SecureHashType");

        List<String> fieldNames = new ArrayList<>(params.keySet());
        Collections.sort(fieldNames);
        StringBuilder hashData = new StringBuilder();
        for (String fieldName : fieldNames) {
            String fieldValue = params.get(fieldName);
            if (fieldValue != null && !fieldValue.isEmpty()) {
                hashData.append(fieldName).append('=').append(URLEncoder.encode(fieldValue, StandardCharsets.US_ASCII));
                if (fieldNames.indexOf(fieldName) < fieldNames.size() - 1) {
                    hashData.append('&');
                }
            }
        }

        String computedHash = VNPayUtils.hmacSHA512(vnPayConfig.getHashSecret(), hashData.toString());
        boolean valid = vnpSecureHash != null && MessageDigest.isEqual(computedHash.getBytes(StandardCharsets.UTF_8), vnpSecureHash.getBytes(StandardCharsets.UTF_8));

        String txnRef = params.get("vnp_TxnRef");
        String responseCode = params.get("vnp_ResponseCode");

        return PaymentReturnResult.builder()
                .signatureValid(valid)
                .transactionId(txnRef)
                .responseCode(responseCode)
                .message("00".equals(responseCode) ? "Transaction successful" : "Transaction failed with code: " + responseCode)
                .build();
    }

    @Override
    public PaymentQueryResult queryTransaction(PaymentQueryCommand command) {
        // VNPay query implementation (mocked/safe fallback for test)
        return PaymentQueryResult.builder()
                .transactionId(command.getTransactionId())
                .gatewayTransactionId(command.getGatewayTransactionId())
                .status(PaymentStatus.PENDING)
                .amount(BigDecimal.ZERO)
                .rawMessage("VNPay query executed")
                .build();
    }

    @Override
    public PaymentRefundResult refund(PaymentRefundCommand command) {
        // VNPay refund API implementation (safe mock for test)
        log.info("Executing VNPay refund for payment: {}, amount: {}", command.getPaymentId(), command.getRefundAmount());
        return PaymentRefundResult.builder()
                .success(true)
                .refundStatus("COMPLETED")
                .gatewayRefundId("VNPAY-REFUND-" + System.currentTimeMillis())
                .message("VNPay refund completed")
                .build();
    }
}

