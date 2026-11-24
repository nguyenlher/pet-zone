package com.petstore.statisticsservice.api.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.springframework.data.domain.Page;

import com.petstore.statisticsservice.api.dto.response.DashboardStatsResponse;
import com.petstore.statisticsservice.api.dto.response.OrderStatsResponse;
import com.petstore.statisticsservice.api.dto.response.PaymentMethodStatsResponse;
import com.petstore.statisticsservice.api.dto.response.RevenueStatsResponse;
import com.petstore.statisticsservice.api.dto.response.SalesChartResponse;
import com.petstore.statisticsservice.api.dto.response.TopPetResponse;
import com.petstore.statisticsservice.api.dto.response.TopProductResponse;
import com.petstore.statisticsservice.domain.model.DashboardStats;
import com.petstore.statisticsservice.domain.model.OrderStats;
import com.petstore.statisticsservice.domain.model.PaymentMethodStats;
import com.petstore.statisticsservice.domain.model.RevenueStats;
import com.petstore.statisticsservice.domain.model.SalesChartData;
import com.petstore.statisticsservice.domain.model.TopPet;
import com.petstore.statisticsservice.domain.model.TopProduct;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface StatisticsResponseMapper {

    DashboardStatsResponse toResponse(DashboardStats domain);
    DashboardStatsResponse.StatCard toResponse(DashboardStats.StatCard domain);

    RevenueStatsResponse toResponse(RevenueStats domain);
    RevenueStatsResponse.RevenueDataPoint toResponse(RevenueStats.RevenueDataPoint domain);

    OrderStatsResponse toResponse(OrderStats domain);
    OrderStatsResponse.OrderStatusDistribution toResponse(OrderStats.OrderStatusDistribution domain);

    TopPetResponse toResponse(TopPet domain);
    default Page<TopPetResponse> toTopPetResponsePage(Page<TopPet> page) {
        if (page == null) {
            return null;
        }
        return page.map(this::toResponse);
    }

    TopProductResponse toResponse(TopProduct domain);
    default Page<TopProductResponse> toTopProductResponsePage(Page<TopProduct> page) {
        if (page == null) {
            return null;
        }
        return page.map(this::toResponse);
    }

    SalesChartResponse toResponse(SalesChartData domain);
    SalesChartResponse.SalesDataPoint toResponse(SalesChartData.SalesDataPoint domain);
    SalesChartResponse.SalesMetrics toResponse(SalesChartData.SalesMetrics domain);

    PaymentMethodStatsResponse toResponse(PaymentMethodStats domain);
    PaymentMethodStatsResponse.PaymentMethodData toResponse(PaymentMethodStats.PaymentMethodData domain);
}
