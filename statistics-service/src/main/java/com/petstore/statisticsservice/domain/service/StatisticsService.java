package com.petstore.statisticsservice.domain.service;

import java.time.LocalDate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.petstore.statisticsservice.domain.model.DashboardStats;
import com.petstore.statisticsservice.domain.model.OrderStats;
import com.petstore.statisticsservice.domain.model.PaymentMethodStats;
import com.petstore.statisticsservice.domain.model.RevenueStats;
import com.petstore.statisticsservice.domain.model.SalesChartData;
import com.petstore.statisticsservice.domain.model.TopPet;
import com.petstore.statisticsservice.domain.model.TopProduct;

public interface StatisticsService {

    DashboardStats getDashboardStats();

    RevenueStats getRevenueStats(LocalDate startDate, LocalDate endDate, String groupBy);

    OrderStats getOrderStats(LocalDate startDate, LocalDate endDate);

    Page<TopPet> getTopSellingPets(int limit, LocalDate startDate, LocalDate endDate, Pageable pageable);

    Page<TopProduct> getTopSellingProducts(int limit, LocalDate startDate, LocalDate endDate, Pageable pageable);

    SalesChartData getSalesChartData(LocalDate startDate, LocalDate endDate);

    PaymentMethodStats getPaymentMethodStats(LocalDate startDate, LocalDate endDate);
}
