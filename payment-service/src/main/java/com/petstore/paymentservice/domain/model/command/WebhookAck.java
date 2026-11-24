package com.petstore.paymentservice.domain.model.command;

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
public class WebhookAck {
    private int httpStatus;           // 200, 400, 401, 500
    private Object responseBody;      // VNPay: {"RspCode":"00","Message":"Confirm Success"}
                                      // SePay: {"success":true}
    @Builder.Default
    private String contentType = "application/json";
}

