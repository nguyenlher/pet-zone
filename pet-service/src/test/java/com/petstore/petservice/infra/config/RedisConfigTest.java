package com.petstore.petservice.infra.config;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;

import static org.mockito.Mockito.mock;

import com.petstore.petservice.domain.model.Pet;
import com.petstore.petservice.domain.model.PetProductImage;
import com.petstore.petservice.domain.model.enums.EntityType;
import com.petstore.petservice.domain.model.enums.Gender;
import com.petstore.petservice.domain.model.enums.PetStatus;

class RedisConfigTest {

    @Test
    @DisplayName("Cache serializer round-trips Java time and nested collections")
    void cacheSerializerRoundTripsDomainModel() {
        GenericJackson2JsonRedisSerializer serializer = RedisConfig.cacheSerializer();
        UUID petId = UUID.randomUUID();

        List<String> colors = new ArrayList<>();
        colors.add("black");
        colors.add("white");

        List<PetProductImage> images = new ArrayList<>();
        images.add(PetProductImage.builder()
                .id(UUID.randomUUID())
                .entityType(EntityType.PET)
                .entityId(petId)
                .imageUrl("http://example.test/pet-1.jpg")
                .isThumbnail(true)
                .displayOrder(1)
                .createdAt(LocalDateTime.of(2026, 1, 2, 3, 4, 5))
                .build());

        Pet pet = Pet.builder()
                .id(petId)
                .name("Milu")
                .gender(Gender.MALE)
                .birthDate(LocalDate.of(2023, 5, 1))
                .price(BigDecimal.valueOf(1_500_000))
                .status(PetStatus.AVAILABLE)
                .colors(colors)
                .images(images)
                .createdAt(LocalDateTime.of(2026, 1, 2, 3, 4, 5))
                .build();

        byte[] bytes = serializer.serialize(pet);
        Object restored = serializer.deserialize(bytes);

        assertThat(restored).isInstanceOf(Pet.class);
        Pet result = (Pet) restored;
        assertThat(result.getName()).isEqualTo("Milu");
        assertThat(result.getBirthDate()).isEqualTo(LocalDate.of(2023, 5, 1));
        assertThat(result.getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 1, 2, 3, 4, 5));
        assertThat(result.getColors()).containsExactly("black", "white");
        assertThat(result.getImages()).hasSize(1);
        assertThat(result.getImages().get(0).getImageUrl()).isEqualTo("http://example.test/pet-1.jpg");
        assertThat(result.getImages().get(0).getIsThumbnail()).isTrue();
    }

    @Test
    @DisplayName("Cache manager exposes the configured TTL per cache")
    void cacheManagerUsesPerCacheTtl() {
        RedisConnectionFactory connectionFactory = mock(RedisConnectionFactory.class);
        RedisCacheManager cacheManager = (RedisCacheManager) new RedisConfig().cacheManager(connectionFactory);
        cacheManager.afterPropertiesSet(); // Spring does this automatically for the bean

        assertThat(ttlOf(cacheManager, "pet:detail:v1")).isEqualTo(Duration.ofMinutes(30));
        assertThat(ttlOf(cacheManager, "product:top-selling:v1")).isEqualTo(Duration.ofMinutes(10));
        assertThat(ttlOf(cacheManager, "breed:all:v1")).isEqualTo(Duration.ofHours(24));
    }

    private static Duration ttlOf(RedisCacheManager cacheManager, String cacheName) {
        return cacheManager.getCacheConfigurations()
                .get(cacheName)
                .getTtlFunction()
                .getTimeToLive(cacheName, "key");
    }
}
