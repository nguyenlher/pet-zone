package com.petstore.paymentservice.unit;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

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
import com.petstore.paymentservice.domain.model.Payment;
import com.petstore.paymentservice.domain.model.command.NormalizedPaymentEvent;
import com.petstore.paymentservice.domain.model.command.PaymentInitCommand;
import com.petstore.paymentservice.domain.model.command.PaymentInitResult;
import com.petstore.paymentservice.domain.model.command.PaymentWebhookCommand;
import com.petstore.paymentservice.domain.model.command.WebhookAck;
import com.petstore.paymentservice.domain.model.enums.PaymentStatus;
import com.petstore.paymentservice.domain.repository.PaymentRepository;
import com.petstore.paymentservice.domain.service.internal.CodPaymentProcessor;
import com.petstore.paymentservice.domain.service.statemachine.PaymentStateMachine;
import com.petstore.paymentservice.infra.gateway.sepay.SePayGateway;
import com.petstore.paymentservice.infra.gateway.vnpay.VNPayGateway;
import com.petstore.paymentservice.utils.properties.SePayProperties;
import com.petstore.paymentservice.utils.properties.VNPayProperties;
import com.petstore.paymentservice.utils.vnpay.VNPayUtils;

class PaymentGatewaysTest {

    private PaymentRepository paymentRepository;
    private CodPaymentProcessor codProcessor;
    private VNPayGateway vnPayGateway;
    private SePayGateway sePayGateway;
    private PaymentStateMachine stateMachine;
    private VNPayProperties vnPayProperties;
    private SePayProperties sePayProperties;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        paymentRepository = Mockito.mock(PaymentRepository.class);
        codProcessor = new CodPaymentProcessor(paymentRepository);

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
        sePayProperties.setApiKey("SEPAY_SECRET_TOKEN_XYZ");
        sePayProperties.setQrTemplate("compact2");
        sePayProperties.setContentPrefix("PZ");
        sePayProperties.setQrBaseUrl("https://qr.sepay.vn/img");
        objectMapper = new ObjectMapper();
        sePayGateway = new SePayGateway(sePayProperties, objectMapper);

        stateMachine = new PaymentStateMachine();
    }

    // 1. Kiểm thử COD Payment Processor
    @Test
    void codPaymentProcessor_CreatesPendingPayment() {
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment p = invocation.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });

        PaymentInitCommand cmd = PaymentInitCommand.builder()
                .orderId(orderId)
                .userId(userId)
                .gatewayCode("COD")
                .amount(BigDecimal.valueOf(250000))
                .currency("VND")
                .build();

        PaymentInitResult result = codProcessor.process(cmd);

        assertNotNull(result);
        assertEquals(PaymentStatus.PENDING, result.getStatus());
        assertEquals("NONE", result.getDisplayType());
        assertTrue(result.getTransactionId().startsWith("COD-"));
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
        assertEquals(PaymentStatus.PENDING, result.getStatus());
        assertEquals("REDIRECT_URL", result.getDisplayType());
        assertTrue(result.getPaymentUrl().contains("vnp_SecureHash="));
        assertTrue(result.getPaymentUrl().contains("vnp_Amount=10000000")); // 100,000 x 100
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
        assertEquals(PaymentStatus.SUCCESS, event.getStatus());
        assertEquals(BigDecimal.valueOf(250000), event.getAmount());
        assertEquals(txnRef, event.getTransactionId());

        WebhookAck ack = vnPayGateway.buildWebhookAck(event);
        assertEquals(200, ack.getHttpStatus());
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
        assertEquals(PaymentStatus.PENDING, result.getStatus());
        assertEquals("EMBEDDED_QR", result.getDisplayType());
        assertEquals("PZ12345678", result.getTransactionId());
        assertTrue(result.getPaymentUrl().contains("https://qr.sepay.vn/img?acc=0333898867&bank=MBBank&amount=350000&des=PZ12345678"));
    }

    @Test
    void sePayGateway_ParseAndVerifyWebhook_ValidPayloadAndAuth() {
        String jsonPayload = """
                {
                    "id": 987654,
                    "gateway": "MBBank",
                    "transactionDate": "2026-11-24 10:00:00",
                    "accountNumber": "0333898867",
                    "code": "PZ12345678",
                    "content": "PZ12345678 chuyen tien mua hang petzone",
                    "transferType": "in",
                    "transferAmount": 350000.0,
                    "accumulated": 5000000.0,
                    "referenceCode": "REF_MB_123"
                }
                """;

        PaymentWebhookCommand cmd = PaymentWebhookCommand.builder()
                .gatewayCode("sepay")
                .httpMethod("POST")
                .rawPayload(jsonPayload)
                .headers(Map.of("authorization", "Apikey SEPAY_SECRET_TOKEN_XYZ"))
                .build();

        NormalizedPaymentEvent event = sePayGateway.parseAndVerifyWebhook(cmd);

        assertNotNull(event);
        assertEquals(PaymentStatus.SUCCESS, event.getStatus());
        assertEquals("987654", event.getEventId());
        assertEquals("PZ12345678", event.getTransactionId());
        assertEquals(BigDecimal.valueOf(350000), event.getAmount());

        WebhookAck ack = sePayGateway.buildWebhookAck(event);
        assertEquals(200, ack.getHttpStatus());
    }

    @Test
    void sePayGateway_ParseAndVerifyWebhook_InvalidApiKey_ThrowsSecurityException() {
        String jsonPayload = "{\"id\": 123}";
        PaymentWebhookCommand cmd = PaymentWebhookCommand.builder()
                .gatewayCode("sepay")
                .httpMethod("POST")
                .rawPayload(jsonPayload)
                .headers(Map.of("authorization", "Apikey WRONG_KEY"))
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

