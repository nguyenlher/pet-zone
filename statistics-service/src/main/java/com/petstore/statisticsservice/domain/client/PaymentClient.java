package com.petstore.statisticsservice.domain.client;

import java.time.LocalDate;
import java.util.Map;

public interface PaymentClient {

    record PaymentStatisticDTO(
            Long totalPayments,
            Long successfulPayments,
            Long pendingPayments,
            Long failedPayments,
            Double totalRevenue,
            Map<String, Long> paymentMethodDistribution,
            Map<String, Long> statusDistribution,
            LocalDate startDate,
            LocalDate endDate
    ) {}

    PaymentStatisticDTO getPaymentStatistics(LocalDate startDate, LocalDate endDate);
}
