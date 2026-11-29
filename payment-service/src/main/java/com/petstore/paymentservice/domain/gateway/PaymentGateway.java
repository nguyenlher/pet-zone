package com.petstore.paymentservice.domain.gateway;

import java.util.Map;

import com.petstore.paymentservice.domain.gateway.model.NormalizedPaymentEvent;
import com.petstore.paymentservice.domain.gateway.model.PaymentInitCommand;
import com.petstore.paymentservice.domain.gateway.model.PaymentInitResult;
import com.petstore.paymentservice.domain.gateway.model.PaymentReturnResult;
import com.petstore.paymentservice.domain.gateway.model.PaymentWebhookCommand;
import com.petstore.paymentservice.domain.gateway.model.WebhookAck;

public interface PaymentGateway {
    String getGatewayCode();
    PaymentInitResult initPayment(PaymentInitCommand command);
    NormalizedPaymentEvent parseAndVerifyWebhook(PaymentWebhookCommand command);
    WebhookAck buildWebhookAck(NormalizedPaymentEvent event);
    PaymentReturnResult handleReturn(Map<String, String> queryParams);
}

