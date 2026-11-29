package com.petstore.statisticsservice.unit.api.rest.priv;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;

import com.petstore.statisticsservice.api.rest.priv.StatisticsPrivateApi;
import com.petstore.statisticsservice.api.dto.response.DashboardStatsResponse;
import com.petstore.statisticsservice.api.dto.response.OrderStatsResponse;
import com.petstore.statisticsservice.api.dto.response.PaymentMethodStatsResponse;
import com.petstore.statisticsservice.api.dto.response.RevenueStatsResponse;
import com.petstore.statisticsservice.api.dto.response.SalesChartResponse;
import com.petstore.statisticsservice.api.dto.response.TopPetResponse;
import com.petstore.statisticsservice.api.dto.response.TopProductResponse;
import com.petstore.statisticsservice.api.mapper.StatisticsResponseMapper;
import com.petstore.statisticsservice.domain.model.DashboardStats;
import com.petstore.statisticsservice.domain.model.OrderStats;
import com.petstore.statisticsservice.domain.model.PaymentMethodStats;
import com.petstore.statisticsservice.domain.model.RevenueStats;
import com.petstore.statisticsservice.domain.model.SalesChartData;
import com.petstore.statisticsservice.domain.model.TopPet;
import com.petstore.statisticsservice.domain.model.TopProduct;
import com.petstore.statisticsservice.domain.service.StatisticsService;

@ExtendWith(MockitoExtension.class)
class StatisticsPrivateApiTest {

    @Mock
    private StatisticsService statisticsService;

    @Mock
    private StatisticsResponseMapper responseMapper;

    private StatisticsPrivateApi controller;

    @BeforeEach
    void setUp() {
        controller = new StatisticsPrivateApi(statisticsService, responseMapper);
    }

    @Test
    @DisplayName("getDashboardStats should return mapped response")
    void testGetDashboardStats() {
        DashboardStats domain = DashboardStats.builder().lastUpdated(LocalDateTime.now()).build();
        DashboardStatsResponse response = DashboardStatsResponse.builder().build();

        when(statisticsService.getDashboardStats()).thenReturn(domain);
        when(responseMapper.toResponse(domain)).thenReturn(response);

        ResponseEntity<DashboardStatsResponse> result = controller.getDashboardStats();

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(result.getBody()).isEqualTo(response);
    }

    @Test
    @DisplayName("getRevenueStats should return mapped response")
    void testGetRevenueStats() {
        LocalDate start = LocalDate.now().minusDays(7);
        LocalDate end = LocalDate.now();
        RevenueStats domain = RevenueStats.builder().totalRevenue(100.0).build();
        RevenueStatsResponse response = RevenueStatsResponse.builder().totalRevenue(100.0).build();

        when(statisticsService.getRevenueStats(start, end, "day")).thenReturn(domain);
        when(responseMapper.toResponse(domain)).thenReturn(response);

        ResponseEntity<RevenueStatsResponse> result = controller.getRevenueStats(start, end, "day");

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(result.getBody()).isEqualTo(response);
    }

    @Test
    @DisplayName("getOrderStats should return mapped response")
    void testGetOrderStats() {
        LocalDate start = LocalDate.now().minusDays(7);
        LocalDate end = LocalDate.now();
        OrderStats domain = OrderStats.builder().totalOrders(50L).build();
        OrderStatsResponse response = OrderStatsResponse.builder().totalOrders(50L).build();

        when(statisticsService.getOrderStats(start, end)).thenReturn(domain);
        when(responseMapper.toResponse(domain)).thenReturn(response);

        ResponseEntity<OrderStatsResponse> result = controller.getOrderStats(start, end);

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(result.getBody()).isEqualTo(response);
    }

    @Test
    @DisplayName("getTopSellingPets should return mapped page")
    void testGetTopSellingPets() {
        Page<TopPet> domainPage = new PageImpl<>(List.of(TopPet.builder().name("Buddy").build()));
        Page<TopPetResponse> responsePage = new PageImpl<>(List.of(TopPetResponse.builder().name("Buddy").build()));

        when(statisticsService.getTopSellingPets(eq(10), any(), any(), any(Pageable.class))).thenReturn(domainPage);
        when(responseMapper.toTopPetResponsePage(domainPage)).thenReturn(responsePage);

        ResponseEntity<Page<TopPetResponse>> result = controller.getTopSellingPets(10, null, null, 0, 10);

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(result.getBody()).isEqualTo(responsePage);
    }

    @Test
    @DisplayName("getTopSellingProducts should return mapped page")
    void testGetTopSellingProducts() {
        Page<TopProduct> domainPage = new PageImpl<>(List.of(TopProduct.builder().name("Product A").build()));
        Page<TopProductResponse> responsePage = new PageImpl<>(List.of(TopProductResponse.builder().name("Product A").build()));

        when(statisticsService.getTopSellingProducts(eq(10), any(), any(), any(Pageable.class))).thenReturn(domainPage);
        when(responseMapper.toTopProductResponsePage(domainPage)).thenReturn(responsePage);

        ResponseEntity<Page<TopProductResponse>> result = controller.getTopSellingProducts(10, null, null, 0, 10);

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(result.getBody()).isEqualTo(responsePage);
    }

    @Test
    @DisplayName("getSalesChartData should return mapped response")
    void testGetSalesChartData() {
        LocalDate start = LocalDate.now().minusDays(7);
        LocalDate end = LocalDate.now();
        SalesChartData domain = SalesChartData.builder().build();
        SalesChartResponse response = SalesChartResponse.builder().build();

        when(statisticsService.getSalesChartData(start, end)).thenReturn(domain);
        when(responseMapper.toResponse(domain)).thenReturn(response);

        ResponseEntity<SalesChartResponse> result = controller.getSalesChartData(start, end);

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(result.getBody()).isEqualTo(response);
    }

    @Test
    @DisplayName("getPaymentMethodStats should return mapped response")
    void testGetPaymentMethodStats() {
        LocalDate start = LocalDate.now().minusDays(7);
        LocalDate end = LocalDate.now();
        PaymentMethodStats domain = PaymentMethodStats.builder().totalAmount(500.0).build();
        PaymentMethodStatsResponse response = PaymentMethodStatsResponse.builder().totalAmount(500.0).build();

        when(statisticsService.getPaymentMethodStats(start, end)).thenReturn(domain);
        when(responseMapper.toResponse(domain)).thenReturn(response);

        ResponseEntity<PaymentMethodStatsResponse> result = controller.getPaymentMethodStats(start, end);

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(result.getBody()).isEqualTo(response);
    }

    @Test
    @DisplayName("getCustomerStats should return ok")
    void testGetCustomerStats() {
        ResponseEntity<Object> result = controller.getCustomerStats();
        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
    }
}
