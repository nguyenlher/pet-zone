package com.petstore.paymentservice.api.rest.priv;

import java.time.LocalDate;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.petstore.paymentservice.api.dto.PaymentStatisticsDto;
import com.petstore.paymentservice.domain.repository.PaymentStatisticsRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Private Payment Statistics Controller for inter-service communication
 * Used by statistics-service to get payment statistics data
 */
@RestController
@RequestMapping("/private/payments/statistics")
@RequiredArgsConstructor
@Slf4j
public class PaymentStatisticsPrivateApi {

    private final PaymentStatisticsRepository paymentStatisticsRepository;

    @GetMapping
    public ResponseEntity<PaymentStatisticsDto> getPaymentStatistics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        log.info("Private API: Getting payment statistics from {} to {}", startDate, endDate);

        Long totalPayments = paymentStatisticsRepository.countTotalPayments();
        Long successfulPayments = paymentStatisticsRepository.countPaymentsByStatus("SUCCESS");
        Long pendingPayments = paymentStatisticsRepository.countPaymentsByStatus("PENDING");
        Long failedPayments = paymentStatisticsRepository.countPaymentsByStatus("FAILED");

        Double totalRevenue = paymentStatisticsRepository.getTotalRevenue(startDate, endDate);
        Map<String, Long> paymentMethodDistribution = paymentStatisticsRepository.getPaymentMethodDistribution(startDate, endDate);
        Map<String, Long> statusDistribution = paymentStatisticsRepository.getStatusDistribution(startDate, endDate);

        PaymentStatisticsDto statistics = PaymentStatisticsDto.builder()
                .totalPayments(totalPayments)
                .successfulPayments(successfulPayments)
                .pendingPayments(pendingPayments)
                .failedPayments(failedPayments)
                .totalRevenue(totalRevenue)
                .paymentMethodDistribution(paymentMethodDistribution)
                .statusDistribution(statusDistribution)
                .startDate(startDate)
                .endDate(endDate)
                .build();

        return ResponseEntity.ok(statistics);
    }
}
