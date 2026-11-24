package com.petstore.statisticsservice.domain.client;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface OrderClient {

    record TopSellingPetDTO(
            String petId,
            String petName,
            Long quantitySold,
            Double totalRevenue
    ) {}

    record OrderStatisticDTO(
            Long totalOrders,
            Long completedOrders,
            Long pendingOrders,
            Long cancelledOrders,
            Map<String, Long> statusDistribution,
            List<TopSellingPetDTO> topSellingPets,
            LocalDate startDate,
            LocalDate endDate
    ) {}

    OrderStatisticDTO getOrderStatistics(LocalDate startDate, LocalDate endDate, Integer topPetsLimit);
}
