package com.petstore.orderservice.api.rest.priv;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.petstore.orderservice.api.dto.OrderStatisticDTO;
import com.petstore.orderservice.domain.model.enums.OrderStatus;
import com.petstore.orderservice.domain.repository.OrderStatisticsRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Private Order Statistics Controller for inter-service communication
 * Used by statistics-service to get order statistics data
 */
@RestController
@RequestMapping("/private/orders/statistics")
@RequiredArgsConstructor
@Slf4j
public class OrderStatisticsPrivateApi {

    private final OrderStatisticsRepository orderStatisticsRepository;

    @GetMapping
    public ResponseEntity<OrderStatisticDTO> getOrderStatistics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false, defaultValue = "10") Integer topPetsLimit
    ) {
        log.info("Private API: Getting order statistics from {} to {}", startDate, endDate);

        int limit = topPetsLimit != null ? topPetsLimit : 10;

        Long totalOrders = orderStatisticsRepository.countTotalOrders();
        Long completedOrders = orderStatisticsRepository.countOrdersByStatus(OrderStatus.DELIVERED.name());
        Long pendingOrders = orderStatisticsRepository.countOrdersByStatus(OrderStatus.PENDING.name());
        Long cancelledOrders = orderStatisticsRepository.countOrdersByStatus(OrderStatus.CANCELLED.name());

        Map<String, Long> statusDistribution = orderStatisticsRepository.getOrderStatusDistribution(startDate, endDate);

        List<OrderStatisticDTO.TopSellingPetDTO> topSellingPets = orderStatisticsRepository
                .getTopSellingPets(limit, startDate, endDate)
                .stream()
                .map(data -> OrderStatisticDTO.TopSellingPetDTO.builder()
                        .petId(data.petId())
                        .petName(data.petName())
                        .quantitySold(data.quantitySold())
                        .totalRevenue(data.totalRevenue())
                        .build())
                .toList();

        OrderStatisticDTO response = OrderStatisticDTO.builder()
                .totalOrders(totalOrders)
                .completedOrders(completedOrders)
                .pendingOrders(pendingOrders)
                .cancelledOrders(cancelledOrders)
                .statusDistribution(statusDistribution)
                .topSellingPets(topSellingPets)
                .startDate(startDate)
                .endDate(endDate)
                .build();

        return ResponseEntity.ok(response);
    }
}
