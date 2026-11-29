package com.petstore.statisticsservice.unit.api.mapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;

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

class StatisticsResponseMapperTest {

    private StatisticsResponseMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = Mappers.getMapper(StatisticsResponseMapper.class);
    }

    @Test
    @DisplayName("Should map DashboardStats to DashboardStatsResponse")
    void testMapDashboardStats() {
        DashboardStats domain = DashboardStats.builder()
                .stats(List.of(DashboardStats.StatCard.builder()
                        .id("revenue")
                        .label("Revenue")
                        .value(1000L)
                        .formatted("$1,000")
                        .change(12.5)
                        .positive(true)
                        .icon("dollar")
                        .color("green")
                        .iconColor("green-dark")
                        .build()))
                .lastUpdated(LocalDateTime.now())
                .build();

        DashboardStatsResponse response = mapper.toResponse(domain);

        assertThat(response).isNotNull();
        assertThat(response.getStats()).hasSize(1);
        assertThat(response.getStats().get(0).getId()).isEqualTo("revenue");
        assertThat(response.getStats().get(0).getValue()).isEqualTo(1000L);
    }

    @Test
    @DisplayName("Should map RevenueStats to RevenueStatsResponse")
    void testMapRevenueStats() {
        RevenueStats domain = RevenueStats.builder()
                .totalRevenue(5000.0)
                .totalTransactions(10)
                .data(List.of(RevenueStats.RevenueDataPoint.builder()
                        .date(LocalDate.now())
                        .revenue(5000.0)
                        .transactionCount(10)
                        .build()))
                .build();

        RevenueStatsResponse response = mapper.toResponse(domain);

        assertThat(response).isNotNull();
        assertThat(response.getTotalRevenue()).isEqualTo(5000.0);
        assertThat(response.getTotalTransactions()).isEqualTo(10);
        assertThat(response.getData()).hasSize(1);
    }

    @Test
    @DisplayName("Should map OrderStats to OrderStatsResponse")
    void testMapOrderStats() {
        OrderStats domain = OrderStats.builder()
                .totalOrders(100L)
                .completedOrders(80L)
                .pendingOrders(15L)
                .cancelledOrders(5L)
                .statusDistribution(List.of(OrderStats.OrderStatusDistribution.builder()
                        .status("COMPLETED")
                        .count(80L)
                        .percentage(80.0)
                        .build()))
                .build();

        OrderStatsResponse response = mapper.toResponse(domain);

        assertThat(response).isNotNull();
        assertThat(response.getTotalOrders()).isEqualTo(100L);
        assertThat(response.getStatusDistribution()).hasSize(1);
    }

    @Test
    @DisplayName("Should map TopPet page to TopPetResponse page")
    void testMapTopPetPage() {
        UUID id = UUID.randomUUID();
        TopPet domain = TopPet.builder()
                .id(id)
                .name("Buddy")
                .imageUrl("url")
                .price(150.0)
                .quantitySold(2L)
                .totalRevenue(300.0)
                .rank(1)
                .build();

        Page<TopPet> page = new PageImpl<>(List.of(domain));
        Page<TopPetResponse> responsePage = mapper.toTopPetResponsePage(page);

        assertThat(responsePage).isNotNull();
        assertThat(responsePage.getContent()).hasSize(1);
        assertThat(responsePage.getContent().get(0).getId()).isEqualTo(id);
        assertThat(responsePage.getContent().get(0).getName()).isEqualTo("Buddy");
    }

    @Test
    @DisplayName("Should map TopProduct page to TopProductResponse page")
    void testMapTopProductPage() {
        UUID id = UUID.randomUUID();
        TopProduct domain = TopProduct.builder()
                .id(id)
                .name("Collar")
                .imageUrl("url")
                .price(25.0)
                .quantitySold(5L)
                .totalRevenue(125.0)
                .rank(1)
                .category("Accessories")
                .build();

        Page<TopProduct> page = new PageImpl<>(List.of(domain));
        Page<TopProductResponse> responsePage = mapper.toTopProductResponsePage(page);

        assertThat(responsePage).isNotNull();
        assertThat(responsePage.getContent()).hasSize(1);
        assertThat(responsePage.getContent().get(0).getCategory()).isEqualTo("Accessories");
    }

    @Test
    @DisplayName("Should map SalesChartData to SalesChartResponse")
    void testMapSalesChartData() {
        SalesChartData domain = SalesChartData.builder()
                .metrics(SalesChartData.SalesMetrics.builder()
                        .totalIncome(1000.0)
                        .totalExpenses(700.0)
                        .netProfit(300.0)
                        .profitMargin(30.0)
                        .build())
                .data(List.of(SalesChartData.SalesDataPoint.builder()
                        .date(LocalDate.now())
                        .income(1000.0)
                        .expenses(700.0)
                        .build()))
                .build();

        SalesChartResponse response = mapper.toResponse(domain);

        assertThat(response).isNotNull();
        assertThat(response.getMetrics().getTotalIncome()).isEqualTo(1000.0);
        assertThat(response.getData()).hasSize(1);
    }

    @Test
    @DisplayName("Should map PaymentMethodStats to PaymentMethodStatsResponse")
    void testMapPaymentMethodStats() {
        PaymentMethodStats domain = PaymentMethodStats.builder()
                .totalAmount(2000.0)
                .data(List.of(PaymentMethodStats.PaymentMethodData.builder()
                        .paymentMethod("VNPAY")
                        .transactionCount(5L)
                        .totalAmount(2000.0)
                        .percentage(100.0)
                        .build()))
                .build();

        PaymentMethodStatsResponse response = mapper.toResponse(domain);

        assertThat(response).isNotNull();
        assertThat(response.getTotalAmount()).isEqualTo(2000.0);
        assertThat(response.getData()).hasSize(1);
    }
}
