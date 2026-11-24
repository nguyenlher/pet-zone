package com.petstore.paymentservice.domain.gateway;

import com.petstore.paymentservice.domain.model.command.PaymentQueryCommand;
import com.petstore.paymentservice.domain.model.command.PaymentQueryResult;

public interface QueryableGateway extends PaymentGateway {
    PaymentQueryResult queryTransaction(PaymentQueryCommand command);
}

