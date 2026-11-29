package com.petstore.paymentservice.domain.gateway;

import com.petstore.paymentservice.domain.gateway.model.PaymentRefundCommand;
import com.petstore.paymentservice.domain.gateway.model.PaymentRefundResult;

public interface RefundableGateway extends PaymentGateway {
    PaymentRefundResult refund(PaymentRefundCommand command);
}

