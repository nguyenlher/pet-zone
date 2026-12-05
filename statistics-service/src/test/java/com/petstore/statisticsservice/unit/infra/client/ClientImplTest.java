package com.petstore.statisticsservice.unit.infra.client;

import java.lang.reflect.Field;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import org.springframework.web.client.RestClient;

import com.petstore.statisticsservice.domain.client.OrderClient;
import com.petstore.statisticsservice.domain.client.PaymentClient;
import com.petstore.statisticsservice.domain.client.PetClient;
import com.petstore.statisticsservice.domain.client.UserClient;
import com.petstore.statisticsservice.infra.client.impl.OrderClientImpl;
import com.petstore.statisticsservice.infra.client.impl.PaymentClientImpl;
import com.petstore.statisticsservice.infra.client.impl.PetClientImpl;
import com.petstore.statisticsservice.infra.client.impl.UserClientImpl;

class ClientImplTest {

    private void setApiKey(Object target, String fieldName, String value) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }

    @Test
    @DisplayName("OrderClientImpl should execute GET and parse response")
    void testOrderClientImpl() throws Exception {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://order-service");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = builder.build();

        OrderClientImpl client = new OrderClientImpl(restClient);
        setApiKey(client, "apiKey", "test-key");

        String json = """
                {
                    "totalOrders": 10,
                    "completedOrders": 8,
                    "pendingOrders": 1,
                    "cancelledOrders": 1,
                    "statusDistribution": {"COMPLETED": 8},
                    "topSellingPets": [
                        {"petId": "11111111-1111-1111-1111-111111111111", "petName": "Dog", "quantitySold": 5, "totalRevenue": 250.0}
                    ]
                }
                """;

        server.expect(requestTo("http://order-service/private/orders/statistics?startDate=2026-01-01&endDate=2026-01-31&topPetsLimit=10"))
                .andExpect(header("X-API-KEY", "test-key"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        OrderClient.OrderStatisticDTO result = client.getOrderStatistics(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), 10);

        assertThat(result).isNotNull();
        assertThat(result.totalOrders()).isEqualTo(10L);
        assertThat(result.completedOrders()).isEqualTo(8L);
        assertThat(result.topSellingPets()).hasSize(1);
        assertThat(result.topSellingPets().get(0).petName()).isEqualTo("Dog");
        server.verify();
    }

    @Test
    @DisplayName("PaymentClientImpl should execute GET and parse response")
    void testPaymentClientImpl() throws Exception {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://payment-service");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = builder.build();

        PaymentClientImpl client = new PaymentClientImpl(restClient);
        setApiKey(client, "apiKey", "test-key");

        String json = """
                {
                    "totalPayments": 50,
                    "successfulPayments": 48,
                    "pendingPayments": 1,
                    "failedPayments": 1,
                    "totalRevenue": 2400.0,
                    "paymentMethodDistribution": {"VNPAY": 48}
                }
                """;

        server.expect(requestTo("http://payment-service/private/payments/statistics?startDate=2026-01-01&endDate=2026-01-31"))
                .andExpect(header("X-API-KEY", "test-key"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        PaymentClient.PaymentStatisticDTO result = client.getPaymentStatistics(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));

        assertThat(result).isNotNull();
        assertThat(result.totalPayments()).isEqualTo(50L);
        assertThat(result.totalRevenue()).isEqualTo(2400.0);
        server.verify();
    }

    @Test
    @DisplayName("PetClientImpl should execute GET and parse response")
    void testPetClientImpl() throws Exception {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://pet-service");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = builder.build();

        PetClientImpl client = new PetClientImpl(restClient);
        setApiKey(client, "apiKey", "test-key");

        String json = """
                {
                    "totalPets": 100,
                    "availablePets": 80,
                    "soldPets": 15,
                    "reservedPets": 5,
                    "topViewedPets": [
                        {"id": "11111111-1111-1111-1111-111111111111", "name": "Cat", "imageUrl": "url", "price": 100.0, "viewCount": 50}
                    ]
                }
                """;

        server.expect(requestTo("http://pet-service/private/pets/statistics?topPetsLimit=5"))
                .andExpect(header("X-API-KEY", "test-key"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        PetClient.PetStatisticDTO result = client.getPetStatistics(5);

        assertThat(result).isNotNull();
        assertThat(result.totalPets()).isEqualTo(100L);
        assertThat(result.topViewedPets()).hasSize(1);
        assertThat(result.topViewedPets().get(0).name()).isEqualTo("Cat");
        server.verify();
    }

    @Test
    @DisplayName("UserClientImpl should execute GET and parse response")
    void testUserClientImpl() throws Exception {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://user-service");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = builder.build();

        UserClientImpl client = new UserClientImpl(restClient);
        setApiKey(client, "apiKey", "test-key");

        String json = """
                {
                    "totalUsers": 200,
                    "activeUsers": 180,
                    "inactiveUsers": 20,
                    "newUsersInPeriod": 15
                }
                """;

        server.expect(requestTo("http://user-service/private/users/statistics?startDate=2026-01-01&endDate=2026-01-31"))
                .andExpect(header("X-API-KEY", "test-key"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        UserClient.UserStatisticDTO result = client.getUserStatistics(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));

        assertThat(result).isNotNull();
        assertThat(result.totalUsers()).isEqualTo(200L);
        assertThat(result.activeUsers()).isEqualTo(180L);
        server.verify();
    }
}
