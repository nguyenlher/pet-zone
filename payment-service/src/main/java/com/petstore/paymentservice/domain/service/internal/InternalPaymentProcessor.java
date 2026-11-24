package com.petstore.paymentservice.domain.service.internal;

import com.petstore.paymentservice.domain.model.command.PaymentInitCommand;
import com.petstore.paymentservice.domain.model.command.PaymentInitResult;

public interface InternalPaymentProcessor {
    boolean supports(String paymentType);
    PaymentInitResult process(PaymentInitCommand command);
}

