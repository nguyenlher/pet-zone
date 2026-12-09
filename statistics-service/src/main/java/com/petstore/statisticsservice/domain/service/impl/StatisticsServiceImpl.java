package com.petstore.statisticsservice.domain.service.impl;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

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
import com.petstore.statisticsservice.domain.service.StatisticsService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class StatisticsServiceImpl implements StatisticsService {

    private final OrderClient orderClient;
    private final PaymentClient paymentClient;
    private final PetClient petClient;
    private final UserClient userClient;

    @Override
    @Cacheable(value = "dashboard:summary", unless = "#result == null")
    public DashboardStats getDashboardStats() {
        log.info("Calculating dashboard statistics (cache miss)");

        try {
            // Query all stats in parallel using CompletableFuture with exception handling
            CompletableFuture<PaymentClient.PaymentStatisticDTO> paymentStatsFuture = CompletableFuture.supplyAsync(() -> {
                try {
                    return paymentClient.getPaymentStatistics(null, null);
                } catch (Exception e) {
                    log.error("Failed to fetch payment statistics", e);
                    return createDefaultPaymentStats();
                }
            });

            CompletableFuture<OrderClient.OrderStatisticDTO> orderStatsFuture = CompletableFuture.supplyAsync(() -> {
                try {
                    return orderClient.getOrderStatistics(null, null, null);
                } catch (Exception e) {
                    log.error("Failed to fetch order statistics", e);
                    return createDefaultOrderStats();
                }
            });

            CompletableFuture<UserClient.UserStatisticDTO> userStatsFuture = CompletableFuture.supplyAsync(() -> {
                try {
                    return userClient.getUserStatistics(null, null);
                } catch (Exception e) {
                    log.error("Failed to fetch user statistics", e);
                    return createDefaultUserStats();
                }
            });

            // Previous month stats for comparison
            LocalDate lastMonthStart = LocalDate.now().minusMonths(1).withDayOfMonth(1);
            LocalDate lastMonthEnd = lastMonthStart.plusMonths(1).minusDays(1);

            CompletableFuture<PaymentClient.PaymentStatisticDTO> lastMonthPaymentFuture = CompletableFuture.supplyAsync(() -> {
                try {
                    return paymentClient.getPaymentStatistics(lastMonthStart, lastMonthEnd);
                } catch (Exception e) {
                    log.error("Failed to fetch last month payment statistics", e);
                    return createDefaultPaymentStats();
                }
            });

            CompletableFuture<OrderClient.OrderStatisticDTO> lastMonthOrderFuture = CompletableFuture.supplyAsync(() -> {
                try {
                    return orderClient.getOrderStatistics(lastMonthStart, lastMonthEnd, null);
                } catch (Exception e) {
                    log.error("Failed to fetch last month order statistics", e);
                    return createDefaultOrderStats();
                }
            });

            CompletableFuture<UserClient.UserStatisticDTO> lastMonthUserFuture = CompletableFuture.supplyAsync(() -> {
                try {
                    return userClient.getUserStatistics(lastMonthStart, lastMonthEnd);
                } catch (Exception e) {
                    log.error("Failed to fetch last month user statistics", e);
                    return createDefaultUserStats();
                }
            });

            // Wait for all to complete
            CompletableFuture.allOf(
                    paymentStatsFuture, orderStatsFuture, userStatsFuture,
                    lastMonthPaymentFuture, lastMonthOrderFuture, lastMonthUserFuture).join();

            // Get results with null safety
            PaymentClient.PaymentStatisticDTO paymentStats = paymentStatsFuture.join();
            OrderClient.OrderStatisticDTO orderStats = orderStatsFuture.join();
            UserClient.UserStatisticDTO userStats = userStatsFuture.join();

            PaymentClient.PaymentStatisticDTO lastMonthPayment = lastMonthPaymentFuture.join();
            OrderClient.OrderStatisticDTO lastMonthOrder = lastMonthOrderFuture.join();
            UserClient.UserStatisticDTO lastMonthUser = lastMonthUserFuture.join();

            // Ensure non-null values with defaults
            paymentStats = paymentStats != null ? paymentStats : createDefaultPaymentStats();
            orderStats = orderStats != null ? orderStats : createDefaultOrderStats();
            userStats = userStats != null ? userStats : createDefaultUserStats();
            lastMonthPayment = lastMonthPayment != null ? lastMonthPayment : createDefaultPaymentStats();
            lastMonthOrder = lastMonthOrder != null ? lastMonthOrder : createDefaultOrderStats();
            lastMonthUser = lastMonthUser != null ? lastMonthUser : createDefaultUserStats();

            // Calculate changes with null safety
            Double revenueChange = calculatePercentageChange(
                    paymentStats.totalRevenue() != null ? paymentStats.totalRevenue() : 0.0,
                    lastMonthPayment.totalRevenue() != null ? lastMonthPayment.totalRevenue() : 0.0);
            Double ordersChange = calculatePercentageChange(
                    orderStats.completedOrders() != null ? orderStats.completedOrders().doubleValue() : 0.0,
                    lastMonthOrder.completedOrders() != null ? lastMonthOrder.completedOrders().doubleValue() : 0.0);
            Double customersChange = calculatePercentageChange(
                    userStats.totalUsers() != null ? userStats.totalUsers().doubleValue() : 0.0,
                    lastMonthUser.newUsersInPeriod() != null ? lastMonthUser.newUsersInPeriod().doubleValue() : 0.0);

            // Build stat cards
            List<DashboardStats.StatCard> stats = new ArrayList<>();

            stats.add(DashboardStats.StatCard.builder()
                    .id("total-revenue")
                    .label("Total Revenue")
                    .value(paymentStats.totalRevenue() != null ? paymentStats.totalRevenue().longValue() : 0L)
                    .formatted(formatCurrency(paymentStats.totalRevenue() != null ? paymentStats.totalRevenue() : 0.0))
                    .change(revenueChange)
                    .positive(revenueChange >= 0)
                    .icon("DollarSign")
                    .color("bg-emerald-50")
                    .iconColor("text-emerald-600")
                    .build());

            stats.add(DashboardStats.StatCard.builder()
                    .id("total-orders")
                    .label("Total Orders")
                    .value(orderStats.completedOrders() != null ? orderStats.completedOrders() : 0L)
                    .formatted(formatNumber(orderStats.completedOrders() != null ? orderStats.completedOrders() : 0L))
                    .change(ordersChange)
                    .positive(ordersChange >= 0)
                    .icon("ShoppingBag")
                    .color("bg-blue-50")
                    .iconColor("text-blue-600")
                    .build());

            stats.add(DashboardStats.StatCard.builder()
                    .id("total-customers")
                    .label("Total Customers")
                    .value(userStats.totalUsers() != null ? userStats.totalUsers() : 0L)
                    .formatted(formatNumber(userStats.totalUsers() != null ? userStats.totalUsers() : 0L))
                    .change(customersChange)
                    .positive(customersChange >= 0)
                    .icon("Users")
                    .color("bg-purple-50")
                    .iconColor("text-purple-600")
                    .build());

            stats.add(DashboardStats.StatCard.builder()
                    .id("pending-orders")
                    .label("Pending Orders")
                    .value(orderStats.pendingOrders() != null ? orderStats.pendingOrders() : 0L)
                    .formatted(formatNumber(orderStats.pendingOrders() != null ? orderStats.pendingOrders() : 0L))
                    .change(0.0)
                    .positive(true)
                    .icon("Truck")
                    .color("bg-orange-50")
                    .iconColor("text-orange-600")
                    .build());

            return DashboardStats.builder()
                    .stats(stats)
                    .lastUpdated(LocalDateTime.now())
                    .build();
        } catch (Exception e) {
            log.error("Error calculating dashboard statistics", e);
            // Return default dashboard with zero values
            return createDefaultDashboard();
        }
    }

    @Override
    @Cacheable(value = "revenue:stats", unless = "#result == null")
    public RevenueStats getRevenueStats(LocalDate startDate, LocalDate endDate, String groupBy) {
        log.info("Calculating revenue statistics: {} to {}, groupBy: {}", startDate, endDate, groupBy);

        PaymentClient.PaymentStatisticDTO paymentStats = paymentClient.getPaymentStatistics(startDate, endDate);
        if (paymentStats == null) {
            paymentStats = createDefaultPaymentStats();
        }

        List<RevenueStats.RevenueDataPoint> dataPoints = new ArrayList<>();
        int transactionCount = paymentStats.successfulPayments() != null ? paymentStats.successfulPayments().intValue() : 0;
        Double totalRevenue = paymentStats.totalRevenue() != null ? paymentStats.totalRevenue() : 0.0;

        if (paymentStats.totalRevenue() != null) {
            dataPoints.add(RevenueStats.RevenueDataPoint.builder()
                    .date(endDate != null ? endDate : LocalDate.now())
                    .revenue(totalRevenue)
                    .transactionCount(transactionCount)
                    .build());
        }

        return RevenueStats.builder()
                .data(dataPoints)
                .totalRevenue(totalRevenue)
                .totalTransactions(transactionCount)
                .build();
    }

    @Override
    @Cacheable(value = "order:stats", unless = "#result == null")
    public OrderStats getOrderStats(LocalDate startDate, LocalDate endDate) {
        log.info("Calculating order statistics: {} to {}", startDate, endDate);

        try {
            OrderClient.OrderStatisticDTO orderStats = orderClient.getOrderStatistics(startDate, endDate, null);

            if (orderStats == null) {
                log.warn("Order statistics returned null, returning empty response");
                return OrderStats.builder()
                        .totalOrders(0L)
                        .completedOrders(0L)
                        .pendingOrders(0L)
                        .cancelledOrders(0L)
                        .statusDistribution(new ArrayList<>())
                        .build();
            }

            List<OrderStats.OrderStatusDistribution> distribution = new ArrayList<>();

            if (orderStats.statusDistribution() != null && orderStats.totalOrders() != null
                    && orderStats.totalOrders() > 0) {
                orderStats.statusDistribution().forEach((status, count) -> {
                    Double percentage = (count.doubleValue() / orderStats.totalOrders()) * 100;
                    distribution.add(OrderStats.OrderStatusDistribution.builder()
                            .status(status)
                            .count(count)
                            .percentage(Math.round(percentage * 100.0) / 100.0)
                            .build());
                });
            }

            return OrderStats.builder()
                    .totalOrders(orderStats.totalOrders() != null ? orderStats.totalOrders() : 0L)
                    .completedOrders(orderStats.completedOrders() != null ? orderStats.completedOrders() : 0L)
                    .pendingOrders(orderStats.pendingOrders() != null ? orderStats.pendingOrders() : 0L)
                    .cancelledOrders(orderStats.cancelledOrders() != null ? orderStats.cancelledOrders() : 0L)
                    .statusDistribution(distribution)
                    .build();
        } catch (Exception e) {
            log.error("Error getting order statistics: {}", e.getMessage(), e);
            return OrderStats.builder()
                    .totalOrders(0L)
                    .completedOrders(0L)
                    .pendingOrders(0L)
                    .cancelledOrders(0L)
                    .statusDistribution(new ArrayList<>())
                    .build();
        }
    }

    @Override
    @Cacheable(value = "top:pets", unless = "#result == null")
    public Page<TopPet> getTopSellingPets(int limit, LocalDate startDate, LocalDate endDate,
            Pageable pageable) {
        log.info("Fetching top {} selling pets", limit);

        OrderClient.OrderStatisticDTO orderStats = orderClient.getOrderStatistics(startDate, endDate, limit);
        List<TopPet> topPets = new ArrayList<>();

        // Fetch pet details once instead of calling pet-service for every pet (N+1 -> 1).
        Map<String, PetClient.TopPetDTO> petDetailById = fetchPetDetailMap();

        int rank = 1;
        if (orderStats != null && orderStats.topSellingPets() != null) {
            for (OrderClient.TopSellingPetDTO pet : orderStats.topSellingPets()) {
                PetClient.TopPetDTO petDetail = petDetailById.get(pet.petId());
                String imageUrl = petDetail != null && petDetail.imageUrl() != null ? petDetail.imageUrl() : "";
                Double price = petDetail != null && petDetail.price() != null ? petDetail.price() : 0.0;

                UUID petUuid;
                try {
                    petUuid = pet.petId() != null ? UUID.fromString(pet.petId()) : UUID.randomUUID();
                } catch (IllegalArgumentException e) {
                    petUuid = UUID.randomUUID();
                }

                topPets.add(TopPet.builder()
                        .id(petUuid)
                        .name(pet.petName())
                        .imageUrl(imageUrl)
                        .price(price)
                        .quantitySold(pet.quantitySold())
                        .totalRevenue(pet.totalRevenue())
                        .rank(rank++)
                        .build());
            }
        }

        return new PageImpl<>(topPets, pageable, topPets.size());
    }

    /**
     * Loads pet details once and indexes them by pet id. Previously this lookup was done
     * inside the top-selling loop, producing one HTTP call per pet.
     */
    private Map<String, PetClient.TopPetDTO> fetchPetDetailMap() {
        try {
            PetClient.PetStatisticDTO petStats = petClient.getPetStatistics(1);
            if (petStats == null || petStats.topViewedPets() == null) {
                return Collections.emptyMap();
            }
            Map<String, PetClient.TopPetDTO> petDetailById = new HashMap<>();
            for (PetClient.TopPetDTO petDetail : petStats.topViewedPets()) {
                if (petDetail != null && petDetail.id() != null) {
                    petDetailById.putIfAbsent(petDetail.id(), petDetail);
                }
            }
            return petDetailById;
        } catch (Exception e) {
            log.warn("Failed to fetch pet details for top selling pets", e);
            return Collections.emptyMap();
        }
    }

    @Override
    @Cacheable(value = "sales:chart", unless = "#result == null")
    public SalesChartData getSalesChartData(LocalDate startDate, LocalDate endDate) {
        log.info("Fetching sales chart data: {} to {}", startDate, endDate);

        try {
            PaymentClient.PaymentStatisticDTO paymentStats = paymentClient.getPaymentStatistics(startDate, endDate);

            List<SalesChartData.SalesDataPoint> dataPoints = new ArrayList<>();
            double totalIncome = (paymentStats != null && paymentStats.totalRevenue() != null)
                    ? paymentStats.totalRevenue()
                    : 0.0;
            // For now, expenses are estimated as 70% of income
            double totalExpenses = totalIncome * 0.7;

            // Generate daily data points for better visualization
            if (startDate != null && endDate != null) {
                LocalDate currentDate = startDate;
                long daysBetween = java.time.temporal.ChronoUnit.DAYS.between(startDate, endDate);
                double dailyIncome = daysBetween > 0 ? totalIncome / daysBetween : totalIncome;
                double dailyExpenses = daysBetween > 0 ? totalExpenses / daysBetween : totalExpenses;

                while (!currentDate.isAfter(endDate)) {
                    dataPoints.add(SalesChartData.SalesDataPoint.builder()
                            .date(currentDate)
                            .income(dailyIncome)
                            .expenses(dailyExpenses)
                            .build());
                    currentDate = currentDate.plusDays(1);
                }
            } else {
                // Create a single data point
                dataPoints.add(SalesChartData.SalesDataPoint.builder()
                        .date(endDate != null ? endDate : LocalDate.now())
                        .income(totalIncome)
                        .expenses(totalExpenses)
                        .build());
            }

            double netProfit = totalIncome - totalExpenses;
            double profitMargin = totalIncome > 0 ? (netProfit / totalIncome) * 100 : 0;

            SalesChartData.SalesMetrics metrics = SalesChartData.SalesMetrics.builder()
                    .totalIncome(totalIncome)
                    .totalExpenses(totalExpenses)
                    .netProfit(netProfit)
                    .profitMargin(Math.round(profitMargin * 100.0) / 100.0)
                    .build();

            return SalesChartData.builder()
                    .data(dataPoints)
                    .metrics(metrics)
                    .build();
        } catch (Exception e) {
            log.error("Error getting sales chart data: {}", e.getMessage(), e);
            return SalesChartData.builder()
                    .data(new ArrayList<>())
                    .metrics(SalesChartData.SalesMetrics.builder()
                            .totalIncome(0.0)
                            .totalExpenses(0.0)
                            .netProfit(0.0)
                            .profitMargin(0.0)
                            .build())
                    .build();
        }
    }

    @Override
    @Cacheable(value = "payment:methods", unless = "#result == null")
    public PaymentMethodStats getPaymentMethodStats(LocalDate startDate, LocalDate endDate) {
        log.info("Fetching payment method statistics: {} to {}", startDate, endDate);

        PaymentClient.PaymentStatisticDTO paymentStats = paymentClient.getPaymentStatistics(startDate, endDate);
        if (paymentStats == null) {
            paymentStats = createDefaultPaymentStats();
        }
        List<PaymentMethodStats.PaymentMethodData> methodData = new ArrayList<>();
        double totalAmount = paymentStats.totalRevenue() != null ? paymentStats.totalRevenue() : 0.0;
        long totalPayments = paymentStats.totalPayments() != null ? paymentStats.totalPayments() : 0L;

        if (paymentStats.paymentMethodDistribution() != null && totalPayments > 0) {
            paymentStats.paymentMethodDistribution().forEach((method, count) -> {
                Double amount = (count.doubleValue() / totalPayments) * totalAmount;
                Double percentage = totalAmount > 0 ? (amount / totalAmount) * 100 : 0.0;

                methodData.add(PaymentMethodStats.PaymentMethodData.builder()
                        .paymentMethod(method)
                        .transactionCount(count)
                        .totalAmount(amount)
                        .percentage(Math.round(percentage * 100.0) / 100.0)
                        .build());
            });
        }

        return PaymentMethodStats.builder()
                .data(methodData)
                .totalAmount(totalAmount)
                .build();
    }

    @Override
    @Cacheable(value = "top:products", unless = "#result == null")
    public Page<TopProduct> getTopSellingProducts(int limit, LocalDate startDate, LocalDate endDate,
            Pageable pageable) {
        log.info("Fetching top {} selling products", limit);

        try {
            OrderClient.OrderStatisticDTO orderStats = orderClient.getOrderStatistics(startDate, endDate, limit);
            List<TopProduct> topProducts = new ArrayList<>();

            int rank = 1;
            if (orderStats != null && orderStats.topSellingPets() != null) {
                for (OrderClient.TopSellingPetDTO pet : orderStats.topSellingPets()) {
                    UUID petUuid;
                    try {
                        petUuid = pet.petId() != null ? UUID.fromString(pet.petId()) : UUID.randomUUID();
                    } catch (IllegalArgumentException e) {
                        petUuid = UUID.randomUUID();
                    }

                    topProducts.add(TopProduct.builder()
                            .id(petUuid)
                            .name(pet.petName())
                            .imageUrl("")
                            .price(0.0)
                            .quantitySold(pet.quantitySold())
                            .totalRevenue(pet.totalRevenue())
                            .rank(rank++)
                            .category("Pet")
                            .build());
                }
            }

            return new PageImpl<>(topProducts, pageable, topProducts.size());
        } catch (Exception e) {
            log.error("Error getting top selling products: {}", e.getMessage(), e);
            return new PageImpl<>(new ArrayList<>(), pageable, 0);
        }
    }

    // Helper methods
    private Double calculatePercentageChange(Double current, Double previous) {
        if (previous == null || previous == 0) {
            return 0.0;
        }
        double change = ((current - previous) / previous) * 100;
        return Math.round(change * 100.0) / 100.0;
    }

    private String formatCurrency(Double amount) {
        NumberFormat formatter = NumberFormat.getCurrencyInstance(Locale.US);
        return formatter.format(amount);
    }

    private String formatNumber(Long number) {
        return NumberFormat.getNumberInstance(Locale.US).format(number);
    }

    // Default DTO creators for fallback when services are unavailable
    private PaymentClient.PaymentStatisticDTO createDefaultPaymentStats() {
        return new PaymentClient.PaymentStatisticDTO(0L, 0L, 0L, 0L, 0.0, Collections.emptyMap(), Collections.emptyMap(), null, null);
    }

    private OrderClient.OrderStatisticDTO createDefaultOrderStats() {
        return new OrderClient.OrderStatisticDTO(0L, 0L, 0L, 0L, Collections.emptyMap(), Collections.emptyList(), null, null);
    }

    private UserClient.UserStatisticDTO createDefaultUserStats() {
        return new UserClient.UserStatisticDTO(0L, 0L, 0L, 0L, null, null);
    }

    private DashboardStats createDefaultDashboard() {
        List<DashboardStats.StatCard> stats = new ArrayList<>();

        stats.add(DashboardStats.StatCard.builder()
                .id("total-revenue")
                .label("Total Revenue")
                .value(0L)
                .formatted("$0.00")
                .change(0.0)
                .positive(true)
                .icon("DollarSign")
                .color("bg-emerald-50")
                .iconColor("text-emerald-600")
                .build());

        stats.add(DashboardStats.StatCard.builder()
                .id("total-orders")
                .label("Total Orders")
                .value(0L)
                .formatted("0")
                .change(0.0)
                .positive(true)
                .icon("ShoppingBag")
                .color("bg-blue-50")
                .iconColor("text-blue-600")
                .build());

        stats.add(DashboardStats.StatCard.builder()
                .id("total-customers")
                .label("Total Customers")
                .value(0L)
                .formatted("0")
                .change(0.0)
                .positive(true)
                .icon("Users")
                .color("bg-purple-50")
                .iconColor("text-purple-600")
                .build());

        stats.add(DashboardStats.StatCard.builder()
                .id("pending-orders")
                .label("Pending Orders")
                .value(0L)
                .formatted("0")
                .change(0.0)
                .positive(true)
                .icon("Truck")
                .color("bg-orange-50")
                .iconColor("text-orange-600")
                .build());

        return DashboardStats.builder()
                .stats(stats)
                .lastUpdated(LocalDateTime.now())
                .build();
    }
}
