package com.petstore.statisticsservice.domain.client;

import java.time.LocalDate;

public interface UserClient {

    record UserStatisticDTO(
            Long totalUsers,
            Long activeUsers,
            Long inactiveUsers,
            Long newUsersInPeriod,
            LocalDate startDate,
            LocalDate endDate
    ) {}

    UserStatisticDTO getUserStatistics(LocalDate startDate, LocalDate endDate);
}
