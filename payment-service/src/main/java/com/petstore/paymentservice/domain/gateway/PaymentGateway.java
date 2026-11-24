package com.petstore.paymentservice.domain.gateway;

import com.petstore.paymentservice.domain.model.command.NormalizedPaymentEvent;
import com.petstore.paymentservice.domain.model.command.PaymentInitCommand;
import com.petstore.paymentservice.domain.model.command.PaymentInitResult;
import com.petstore.paymentservice.domain.model.command.PaymentReturnCommand;
import com.petstore.paymentservice.domain.model.command.PaymentReturnResult;
import com.petstore.paymentservice.domain.model.command.PaymentWebhookCommand;
import com.petstore.paymentservice.domain.model.command.WebhookAck;

public interface PaymentGateway {
    String getGatewayCode();
    PaymentInitResult initPayment(PaymentInitCommand command);
    NormalizedPaymentEvent parseAndVerifyWebhook(PaymentWebhookCommand command);
    WebhookAck buildWebhookAck(NormalizedPaymentEvent event);
    PaymentReturnResult handleReturn(PaymentReturnCommand command);
}

