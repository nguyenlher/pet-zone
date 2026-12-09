package com.petstore.statisticsservice.unit.domain.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.petstore.statisticsservice.domain.client.OrderClient;
import com.petstore.statisticsservice.domain.client.PaymentClient;
import com.petstore.statisticsservice.domain.client.PetClient;
import com.petstore.statisticsservice.domain.client.UserClient;
import com.petstore.statisticsservice.domain.model.DashboardStats;
import com.petstore.statisticsservice.domain.model.OrderStats;
import com.petstore.statisticsservice.domain.model.PaymentMethodStats;
import com.petstore.statisticsservice.domain.model.RevenueStats;
import com.petstore.statisticsservice.domain.model.SalesChartData;
import com.petstore.statisticsservice.domain.model.TopPet;
import com.petstore.statisticsservice.domain.model.TopProduct;
import com.petstore.statisticsservice.domain.service.impl.StatisticsServiceImpl;

@ExtendWith(MockitoExtension.class)
class StatisticsServiceImplTest {

    @Mock
    private OrderClient orderClient;

    @Mock
    private PaymentClient paymentClient;

    @Mock
    private PetClient petClient;

    @Mock
    private UserClient userClient;

    private StatisticsServiceImpl statisticsService;

    @BeforeEach
    void setUp() {
        statisticsService = new StatisticsServiceImpl(orderClient, paymentClient, petClient, userClient);
    }

    @Test
    @DisplayName("getDashboardStats should return calculated stats when clients succeed")
    void testGetDashboardStats_Success() {
        PaymentClient.PaymentStatisticDTO currentPayment = new PaymentClient.PaymentStatisticDTO(
                100L, 95L, 3L, 2L, 50000.0, Map.of("VNPAY", 95L), Map.of("COMPLETED", 95L), null, null);
        PaymentClient.PaymentStatisticDTO lastMonthPayment = new PaymentClient.PaymentStatisticDTO(
                80L, 75L, 2L, 3L, 40000.0, Map.of("VNPAY", 75L), Map.of("COMPLETED", 75L), null, null);

        OrderClient.OrderStatisticDTO currentOrder = new OrderClient.OrderStatisticDTO(
                50L, 45L, 3L, 2L, Map.of("COMPLETED", 45L), List.of(), null, null);
        OrderClient.OrderStatisticDTO lastMonthOrder = new OrderClient.OrderStatisticDTO(
                40L, 35L, 3L, 2L, Map.of("COMPLETED", 35L), List.of(), null, null);

        UserClient.UserStatisticDTO currentUser = new UserClient.UserStatisticDTO(
                200L, 180L, 20L, 20L, null, null);
        UserClient.UserStatisticDTO lastMonthUser = new UserClient.UserStatisticDTO(
                180L, 160L, 20L, 15L, null, null);

        when(paymentClient.getPaymentStatistics(null, null)).thenReturn(currentPayment);
        when(paymentClient.getPaymentStatistics(any(LocalDate.class), any(LocalDate.class))).thenReturn(lastMonthPayment);

        when(orderClient.getOrderStatistics(null, null, null)).thenReturn(currentOrder);
        when(orderClient.getOrderStatistics(any(LocalDate.class), any(LocalDate.class), eq(null))).thenReturn(lastMonthOrder);

        when(userClient.getUserStatistics(null, null)).thenReturn(currentUser);
        when(userClient.getUserStatistics(any(LocalDate.class), any(LocalDate.class))).thenReturn(lastMonthUser);

        DashboardStats dashboardStats = statisticsService.getDashboardStats();

        assertThat(dashboardStats).isNotNull();
        assertThat(dashboardStats.getStats()).hasSize(4);
        assertThat(dashboardStats.getStats().get(0).getId()).isEqualTo("total-revenue");
        assertThat(dashboardStats.getStats().get(0).getValue()).isEqualTo(50000L);
        assertThat(dashboardStats.getStats().get(1).getId()).isEqualTo("total-orders");
        assertThat(dashboardStats.getStats().get(1).getValue()).isEqualTo(45L);
        assertThat(dashboardStats.getStats().get(2).getId()).isEqualTo("total-customers");
        assertThat(dashboardStats.getStats().get(2).getValue()).isEqualTo(200L);
        assertThat(dashboardStats.getStats().get(3).getId()).isEqualTo("pending-orders");
        assertThat(dashboardStats.getStats().get(3).getValue()).isEqualTo(3L);
    }

    @Test
    @DisplayName("getDashboardStats should fallback to defaults when client throws exception")
    void testGetDashboardStats_FallbackOnError() {
        when(paymentClient.getPaymentStatistics(any(), any()))
                .thenThrow(new RuntimeException("Connection failed"));

        when(orderClient.getOrderStatistics(any(), any(), any()))
                .thenThrow(new RuntimeException("Connection failed"));

        when(userClient.getUserStatistics(any(), any()))
                .thenThrow(new RuntimeException("Connection failed"));

        DashboardStats dashboardStats = statisticsService.getDashboardStats();

        assertThat(dashboardStats).isNotNull();
        assertThat(dashboardStats.getStats()).hasSize(4);
        assertThat(dashboardStats.getStats().get(0).getValue()).isEqualTo(0L);
        assertThat(dashboardStats.getStats().get(1).getValue()).isEqualTo(0L);
    }

    @Test
    @DisplayName("getRevenueStats should calculate revenue data points correctly")
    void testGetRevenueStats() {
        LocalDate startDate = LocalDate.of(2026, 1, 1);
        LocalDate endDate = LocalDate.of(2026, 1, 31);
        PaymentClient.PaymentStatisticDTO paymentDto = new PaymentClient.PaymentStatisticDTO(
                100L, 90L, 5L, 5L, 45000.0, Map.of(), Map.of(), startDate, endDate);

        when(paymentClient.getPaymentStatistics(startDate, endDate)).thenReturn(paymentDto);

        RevenueStats stats = statisticsService.getRevenueStats(startDate, endDate, "day");

        assertThat(stats).isNotNull();
        assertThat(stats.getTotalRevenue()).isEqualTo(45000.0);
        assertThat(stats.getTotalTransactions()).isEqualTo(90);
        assertThat(stats.getData()).hasSize(1);
        assertThat(stats.getData().get(0).getRevenue()).isEqualTo(45000.0);
        assertThat(stats.getData().get(0).getTransactionCount()).isEqualTo(90);
    }

    @Test
    @DisplayName("getOrderStats should calculate distributions and percentages")
    void testGetOrderStats() {
        LocalDate startDate = LocalDate.of(2026, 1, 1);
        LocalDate endDate = LocalDate.of(2026, 1, 31);
        OrderClient.OrderStatisticDTO orderDto = new OrderClient.OrderStatisticDTO(
                100L, 80L, 15L, 5L,
                Map.of("COMPLETED", 80L, "PENDING", 15L, "CANCELLED", 5L),
                List.of(), startDate, endDate);

        when(orderClient.getOrderStatistics(startDate, endDate, null)).thenReturn(orderDto);

        OrderStats stats = statisticsService.getOrderStats(startDate, endDate);

        assertThat(stats).isNotNull();
        assertThat(stats.getTotalOrders()).isEqualTo(100L);
        assertThat(stats.getCompletedOrders()).isEqualTo(80L);
        assertThat(stats.getPendingOrders()).isEqualTo(15L);
        assertThat(stats.getCancelledOrders()).isEqualTo(5L);
        assertThat(stats.getStatusDistribution()).hasSize(3);
    }

    @Test
    @DisplayName("getOrderStats should handle null safely")
    void testGetOrderStats_NullSafe() {
        when(orderClient.getOrderStatistics(null, null, null)).thenReturn(null);

        OrderStats stats = statisticsService.getOrderStats(null, null);

        assertThat(stats).isNotNull();
        assertThat(stats.getTotalOrders()).isEqualTo(0L);
        assertThat(stats.getStatusDistribution()).isEmpty();
    }

    @Test
    @DisplayName("getTopSellingPets should rank pets and enrich with PetClient details")
    void testGetTopSellingPets() {
        UUID petId = UUID.randomUUID();
        OrderClient.TopSellingPetDTO pet1 = new OrderClient.TopSellingPetDTO(petId.toString(), "Fluffy", 10L, 500.0);
        OrderClient.OrderStatisticDTO orderDto = new OrderClient.OrderStatisticDTO(
                10L, 10L, 0L, 0L, Map.of(), List.of(pet1), null, null);

        PetClient.TopPetDTO catalogPet = new PetClient.TopPetDTO(petId.toString(), "Fluffy", "http://image.url", 50.0, 100);
        PetClient.PetStatisticDTO petStats = new PetClient.PetStatisticDTO(100L, 90L, 10L, 0L, List.of(catalogPet));

        when(orderClient.getOrderStatistics(null, null, 10)).thenReturn(orderDto);
        when(petClient.getPetStatistics(1)).thenReturn(petStats);

        Pageable pageable = PageRequest.of(0, 10);
        Page<TopPet> result = statisticsService.getTopSellingPets(10, null, null, pageable);

        assertThat(result).isNotNull();
        assertThat(result.getContent()).hasSize(1);
        TopPet topPet = result.getContent().get(0);
        assertThat(topPet.getId()).isEqualTo(petId);
        assertThat(topPet.getName()).isEqualTo("Fluffy");
        assertThat(topPet.getImageUrl()).isEqualTo("http://image.url");
        assertThat(topPet.getQuantitySold()).isEqualTo(10L);
        assertThat(topPet.getTotalRevenue()).isEqualTo(500.0);
        assertThat(topPet.getRank()).isEqualTo(1);
    }

    @Test
    @DisplayName("getTopSellingPets should call PetClient once for the whole page (no N+1)")
    void testGetTopSellingPetsFetchesPetDetailsOnce() {
        UUID firstPetId = UUID.randomUUID();
        UUID secondPetId = UUID.randomUUID();

        OrderClient.TopSellingPetDTO firstPet =
                new OrderClient.TopSellingPetDTO(firstPetId.toString(), "Fluffy", 10L, 500.0);
        OrderClient.TopSellingPetDTO secondPet =
                new OrderClient.TopSellingPetDTO(secondPetId.toString(), "Buddy", 8L, 400.0);
        OrderClient.OrderStatisticDTO orderDto = new OrderClient.OrderStatisticDTO(
                18L, 18L, 0L, 0L, Map.of(), List.of(firstPet, secondPet), null, null);

        PetClient.TopPetDTO firstDetail =
                new PetClient.TopPetDTO(firstPetId.toString(), "Fluffy", "http://image.1", 50.0, 100);
        PetClient.TopPetDTO secondDetail =
                new PetClient.TopPetDTO(secondPetId.toString(), "Buddy", "http://image.2", 60.0, 90);
        PetClient.PetStatisticDTO petStats =
                new PetClient.PetStatisticDTO(200L, 180L, 20L, 0L, List.of(firstDetail, secondDetail));

        when(orderClient.getOrderStatistics(null, null, 10)).thenReturn(orderDto);
        when(petClient.getPetStatistics(1)).thenReturn(petStats);

        Page<TopPet> result = statisticsService.getTopSellingPets(10, null, null, PageRequest.of(0, 10));

        assertThat(result.getContent()).hasSize(2);
        assertThat(result.getContent().get(0).getImageUrl()).isEqualTo("http://image.1");
        assertThat(result.getContent().get(1).getImageUrl()).isEqualTo("http://image.2");
        verify(petClient, times(1)).getPetStatistics(1);
    }

    @Test
    @DisplayName("getTopSellingProducts should return ranked products")
    void testGetTopSellingProducts() {
        UUID petId = UUID.randomUUID();
        OrderClient.TopSellingPetDTO pet1 = new OrderClient.TopSellingPetDTO(petId.toString(), "Golden Retriever", 5L, 2500.0);
        OrderClient.OrderStatisticDTO orderDto = new OrderClient.OrderStatisticDTO(
                5L, 5L, 0L, 0L, Map.of(), List.of(pet1), null, null);

        when(orderClient.getOrderStatistics(null, null, 10)).thenReturn(orderDto);

        Pageable pageable = PageRequest.of(0, 10);
        Page<TopProduct> result = statisticsService.getTopSellingProducts(10, null, null, pageable);

        assertThat(result).isNotNull();
        assertThat(result.getContent()).hasSize(1);
        TopProduct product = result.getContent().get(0);
        assertThat(product.getId()).isEqualTo(petId);
        assertThat(product.getName()).isEqualTo("Golden Retriever");
        assertThat(product.getQuantitySold()).isEqualTo(5L);
        assertThat(product.getCategory()).isEqualTo("Pet");
    }

    @Test
    @DisplayName("getSalesChartData should generate daily points for date range")
    void testGetSalesChartData_DateRange() {
        LocalDate start = LocalDate.of(2026, 1, 1);
        LocalDate end = LocalDate.of(2026, 1, 5);
        PaymentClient.PaymentStatisticDTO paymentDto = new PaymentClient.PaymentStatisticDTO(
                20L, 20L, 0L, 0L, 4000.0, Map.of(), Map.of(), start, end);

        when(paymentClient.getPaymentStatistics(start, end)).thenReturn(paymentDto);

        SalesChartData chartData = statisticsService.getSalesChartData(start, end);

        assertThat(chartData).isNotNull();
        assertThat(chartData.getMetrics().getTotalIncome()).isEqualTo(4000.0);
        assertThat(chartData.getMetrics().getTotalExpenses()).isEqualTo(2800.0);
        assertThat(chartData.getMetrics().getNetProfit()).isEqualTo(1200.0);
        assertThat(chartData.getData()).hasSize(5);
    }

    @Test
    @DisplayName("getPaymentMethodStats should calculate percentages per method")
    void testGetPaymentMethodStats() {
        PaymentClient.PaymentStatisticDTO paymentDto = new PaymentClient.PaymentStatisticDTO(
                100L, 100L, 0L, 0L, 10000.0, Map.of("VNPAY", 60L, "COD", 40L), Map.of(), null, null);

        when(paymentClient.getPaymentStatistics(null, null)).thenReturn(paymentDto);

        PaymentMethodStats stats = statisticsService.getPaymentMethodStats(null, null);

        assertThat(stats).isNotNull();
        assertThat(stats.getTotalAmount()).isEqualTo(10000.0);
        assertThat(stats.getData()).hasSize(2);
    }
}
