package com.petstore.paymentservice.unit;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.Mockito;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petstore.paymentservice.domain.client.OrderClient;
import com.petstore.paymentservice.domain.gateway.PaymentGatewayRegistry;
import com.petstore.paymentservice.domain.model.Payment;
import com.petstore.paymentservice.domain.gateway.model.NormalizedPaymentEvent;
import com.petstore.paymentservice.domain.gateway.model.PaymentInitCommand;
import com.petstore.paymentservice.domain.gateway.model.PaymentInitResult;
import com.petstore.paymentservice.domain.gateway.model.PaymentWebhookCommand;
import com.petstore.paymentservice.domain.gateway.model.WebhookAck;
import com.petstore.paymentservice.domain.model.enums.PaymentMethod;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;
import com.petstore.paymentservice.domain.repository.PaymentRepository;
import com.petstore.paymentservice.domain.service.PaymentExecutionService;
import com.petstore.paymentservice.domain.service.PaymentService;
import com.petstore.paymentservice.domain.service.impl.PaymentServiceImpl;
import com.petstore.paymentservice.domain.service.statemachine.PaymentStateMachine;
import com.petstore.paymentservice.infra.gateway.sepay.SePayGateway;
import com.petstore.paymentservice.infra.gateway.vnpay.VNPayGateway;
import com.petstore.paymentservice.utils.properties.SePayProperties;
import com.petstore.paymentservice.utils.properties.VNPayProperties;
import com.petstore.paymentservice.utils.vnpay.VNPayUtils;

class PaymentGatewaysTest {

    private PaymentRepository paymentRepository;
    private OrderClient orderClient;
    private PaymentServiceImpl paymentService;
    private VNPayGateway vnPayGateway;
    private SePayGateway sePayGateway;
    private PaymentStateMachine stateMachine;
    private VNPayProperties vnPayProperties;
    private SePayProperties sePayProperties;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        paymentRepository = Mockito.mock(PaymentRepository.class);
        orderClient = Mockito.mock(OrderClient.class);
        PaymentGatewayRegistry gatewayRegistry = Mockito.mock(PaymentGatewayRegistry.class);
        PaymentExecutionService executionService = Mockito.mock(PaymentExecutionService.class);
        paymentService = new PaymentServiceImpl(gatewayRegistry, paymentRepository, orderClient, executionService);

        vnPayProperties = new VNPayProperties();
        vnPayProperties.setTmnCode("TEST_TMN");
        vnPayProperties.setHashSecret("SECRET_KEY_1234567890");
        vnPayProperties.setPayUrl("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html");
        vnPayProperties.setReturnUrl("http://localhost:5173/payment/callback");
        vnPayProperties.setCurrency("VND");
        vnPayProperties.setVersion("2.1.0");
        vnPayProperties.setCommand("pay");
        vnPayProperties.setOrderType("other");
        vnPayGateway = new VNPayGateway(vnPayProperties);

        sePayProperties = new SePayProperties();
        sePayProperties.setAccountNumber("0333898867");
        sePayProperties.setBankCode("MBBank");
        sePayProperties.setAccountName("PETZONE STORE");
        sePayProperties.setWebhookSecret("SEPAY_HMAC_SECRET_KEY");
        sePayProperties.setQrTemplate("compact2");
        sePayProperties.setContentPrefix("PZ");
        sePayProperties.setQrBaseUrl("https://qr.sepay.vn/img");
        objectMapper = new ObjectMapper();
        sePayGateway = new SePayGateway(sePayProperties, objectMapper);

        stateMachine = new PaymentStateMachine();
    }

    // 1. Kiểm thử COD Payment
    @Test
    void codPayment_CreatesPendingPayment() {
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(orderClient.getOrder(orderId)).thenReturn(new OrderClient.OrderInfo(orderId, userId, 250000.0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment p = invocation.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });

        PaymentService.PaymentResult result = paymentService.createPayment(orderId, PaymentMethod.COD, "127.0.0.1");

        assertNotNull(result);
        assertEquals(PaymentStatus.PENDING, result.status());
        assertEquals(orderId, result.orderId());
        assertEquals(null, result.paymentUrl());
    }

    // 2. Kiểm thử VNPay Gateway
    @Test
    void vnPayGateway_InitPayment_GeneratesSignedUrl() {
        UUID orderId = UUID.randomUUID();
        PaymentInitCommand cmd = PaymentInitCommand.builder()
                .orderId(orderId)
                .amount(BigDecimal.valueOf(100000))
                .currency("VND")
                .clientIp("127.0.0.1")
                .build();

        PaymentInitResult result = vnPayGateway.initPayment(cmd);

        assertNotNull(result);
        assertEquals(PaymentStatus.PENDING, result.status());
        assertEquals("REDIRECT_URL", result.displayType());
        assertTrue(result.paymentUrl().contains("vnp_SecureHash="));
        assertTrue(result.paymentUrl().contains("vnp_Amount=10000000")); // 100,000 x 100
    }

    @Test
    void vnPayGateway_ParseAndVerifyWebhook_ValidSignature() {
        String txnRef = "TXN12345";
        String amount = "25000000"; // 250,000 VND x 100
        String responseCode = "00";
        String transactionNo = "99887766";

        Map<String, String> queryParams = new HashMap<>();
        queryParams.put("vnp_Amount", amount);
        queryParams.put("vnp_BankCode", "NCB");
        queryParams.put("vnp_ResponseCode", responseCode);
        queryParams.put("vnp_TransactionNo", transactionNo);
        queryParams.put("vnp_TxnRef", txnRef);

        // Tạo hash hợp lệ
        String hashData = "vnp_Amount=" + amount +
                "&vnp_BankCode=NCB" +
                "&vnp_ResponseCode=" + responseCode +
                "&vnp_TransactionNo=" + transactionNo +
                "&vnp_TxnRef=" + txnRef;
        String secureHash = VNPayUtils.hmacSHA512(vnPayProperties.getHashSecret(), hashData);
        queryParams.put("vnp_SecureHash", secureHash);

        PaymentWebhookCommand cmd = PaymentWebhookCommand.builder()
                .gatewayCode("vnpay")
                .httpMethod("GET")
                .queryParams(queryParams)
                .build();

        NormalizedPaymentEvent event = vnPayGateway.parseAndVerifyWebhook(cmd);

        assertNotNull(event);
        assertEquals(PaymentStatus.SUCCESS, event.status());
        assertEquals(BigDecimal.valueOf(250000), event.amount());
        assertEquals(txnRef, event.transactionId());

        WebhookAck ack = vnPayGateway.buildWebhookAck(event);
        assertEquals(200, ack.httpStatus());
    }

    @Test
    void vnPayGateway_ParseAndVerifyWebhook_TamperedSignature_ThrowsSecurityException() {
        Map<String, String> queryParams = new HashMap<>();
        queryParams.put("vnp_Amount", "25000000");
        queryParams.put("vnp_TxnRef", "TXN12345");
        queryParams.put("vnp_ResponseCode", "00");
        queryParams.put("vnp_SecureHash", "FAKE_SIGNATURE_HASH");

        PaymentWebhookCommand cmd = PaymentWebhookCommand.builder()
                .gatewayCode("vnpay")
                .httpMethod("GET")
                .queryParams(queryParams)
                .build();

        assertThrows(SecurityException.class, () -> vnPayGateway.parseAndVerifyWebhook(cmd));
    }

    // 3. Kiểm thử SePay Gateway
    @Test
    void sePayGateway_InitPayment_GeneratesVietQrUrl() {
        UUID orderId = UUID.fromString("12345678-1234-1234-1234-123456789abc");
        PaymentInitCommand cmd = PaymentInitCommand.builder()
                .orderId(orderId)
                .amount(BigDecimal.valueOf(350000))
                .currency("VND")
                .build();

        PaymentInitResult result = sePayGateway.initPayment(cmd);

        assertNotNull(result);
        assertEquals(PaymentStatus.PENDING, result.status());
        assertEquals("EMBEDDED_QR", result.displayType());
        assertEquals("PZ12345678", result.transactionId());
        assertTrue(result.paymentUrl().contains("https://qr.sepay.vn/img?acc=0333898867&bank=MBBank&amount=350000&des=PZ12345678"));
    }

    @Test
    void sePayGateway_ParseAndVerifyWebhook_ValidHmacSha256() throws Exception {
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        String jsonPayload = """
                {
                    "id": 987655,
                    "content": "PZ12345678 thanh toan",
                    "transferType": "in",
                    "transferAmount": 500000.0
                }
                """;

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("SEPAY_HMAC_SECRET_KEY".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String hex = HexFormat.of().formatHex(mac.doFinal((timestamp + "." + jsonPayload).getBytes(StandardCharsets.UTF_8)));

        PaymentWebhookCommand cmd = PaymentWebhookCommand.builder()
                .gatewayCode("sepay")
                .httpMethod("POST")
                .rawPayload(jsonPayload)
                .headers(Map.of(
                        "x-sepay-signature", "sha256=" + hex,
                        "x-sepay-timestamp", timestamp
                ))
                .build();

        NormalizedPaymentEvent event = sePayGateway.parseAndVerifyWebhook(cmd);

        assertNotNull(event);
        assertEquals(PaymentStatus.SUCCESS, event.status());
        assertEquals("987655", event.eventId());
        assertEquals("PZ12345678", event.transactionId());
        assertEquals(BigDecimal.valueOf(500000), event.amount());

        WebhookAck ack = sePayGateway.buildWebhookAck(event);
        assertEquals(200, ack.httpStatus());
    }

    @Test
    void sePayGateway_ParseAndVerifyWebhook_InvalidHmacSha256_ThrowsSecurityException() {
        String timestamp = String.valueOf(Instant.now().getEpochSecond());

        PaymentWebhookCommand cmd = PaymentWebhookCommand.builder()
                .gatewayCode("sepay")
                .httpMethod("POST")
                .rawPayload("{\"id\": 123}")
                .headers(Map.of(
                        "x-sepay-signature", "sha256=deadbeef",
                        "x-sepay-timestamp", timestamp
                ))
                .build();

        assertThrows(SecurityException.class, () -> sePayGateway.parseAndVerifyWebhook(cmd));
    }

    // 4. Kiểm thử Payment State Machine
    @Test
    void paymentStateMachine_ValidAndInvalidTransitions() {
        // Hợp lệ
        assertTrue(stateMachine.canTransition(PaymentStatus.PENDING, PaymentStatus.SUCCESS));
        assertTrue(stateMachine.canTransition(PaymentStatus.PENDING, PaymentStatus.FAILED));
        assertTrue(stateMachine.canTransition(PaymentStatus.PENDING, PaymentStatus.EXPIRED));
        assertTrue(stateMachine.canTransition(PaymentStatus.SUCCESS, PaymentStatus.REFUND_PENDING));
        assertTrue(stateMachine.canTransition(PaymentStatus.REFUND_PENDING, PaymentStatus.PARTIALLY_REFUNDED));
        assertTrue(stateMachine.canTransition(PaymentStatus.REFUND_PENDING, PaymentStatus.REFUNDED));
        assertTrue(stateMachine.canTransition(PaymentStatus.PARTIALLY_REFUNDED, PaymentStatus.REFUND_PENDING));

        // Không hợp lệ
        assertFalse(stateMachine.canTransition(PaymentStatus.SUCCESS, PaymentStatus.FAILED));
        assertFalse(stateMachine.canTransition(PaymentStatus.FAILED, PaymentStatus.SUCCESS));
        assertFalse(stateMachine.canTransition(PaymentStatus.EXPIRED, PaymentStatus.SUCCESS));
        assertFalse(stateMachine.canTransition(PaymentStatus.REFUNDED, PaymentStatus.SUCCESS));

        assertThrows(IllegalStateException.class, () ->
                stateMachine.validateTransition(PaymentStatus.EXPIRED, PaymentStatus.SUCCESS));
    }
}

