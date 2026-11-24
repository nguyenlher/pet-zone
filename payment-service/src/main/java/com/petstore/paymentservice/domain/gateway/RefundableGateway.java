package com.petstore.paymentservice.domain.gateway;

import com.petstore.paymentservice.domain.model.command.PaymentRefundCommand;
import com.petstore.paymentservice.domain.model.command.PaymentRefundResult;

public interface RefundableGateway extends PaymentGateway {
    PaymentRefundResult refund(PaymentRefundCommand command);
}

