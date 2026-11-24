package com.petstore.paymentservice.domain.model.command;

import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentReturnCommand {
    private String gatewayCode;
    private Map<String, String> queryParams;
}

