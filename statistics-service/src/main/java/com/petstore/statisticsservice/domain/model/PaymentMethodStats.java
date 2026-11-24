package com.petstore.statisticsservice.domain.model;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentMethodStats {
    private List<PaymentMethodData> data;
    private Double totalAmount;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PaymentMethodData {
        private String paymentMethod;
        private Long transactionCount;
        private Double totalAmount;
        private Double percentage;
    }
}
