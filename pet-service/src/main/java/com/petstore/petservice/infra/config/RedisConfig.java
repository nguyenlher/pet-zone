package com.petstore.petservice.infra.config;

import java.time.Duration;

import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

@Configuration
@EnableCaching
public class RedisConfig {

    /**
     * Shared ObjectMapper for cache values.
     *
     * <p>JavaTimeModule is required because domain models contain {@link java.time.LocalDate}
     * and {@link java.time.LocalDateTime}. Default typing keeps concrete types for nested
     * objects/lists (for example {@code List<PetProductImage>} and enums) when reading back
     * from Redis.</p>
     */
    static ObjectMapper cacheObjectMapper() {
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        objectMapper.activateDefaultTyping(
                objectMapper.getPolymorphicTypeValidator(),
                ObjectMapper.DefaultTyping.NON_FINAL,
                JsonTypeInfo.As.PROPERTY
        );
        return objectMapper;
    }

    static GenericJackson2JsonRedisSerializer cacheSerializer() {
        return new GenericJackson2JsonRedisSerializer(cacheObjectMapper());
    }

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);

        GenericJackson2JsonRedisSerializer serializer = cacheSerializer();
        template.setKeySerializer(new StringRedisSerializer());
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(serializer);
        template.setHashValueSerializer(serializer);

        template.afterPropertiesSet();
        return template;
    }

    @Bean
    public CacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        GenericJackson2JsonRedisSerializer serializer = cacheSerializer();

        RedisCacheConfiguration base = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(30)) // Default TTL: 30 minutes
                .serializeKeysWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(new StringRedisSerializer())
                )
                .serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(serializer)
                )
                .disableCachingNullValues();

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(base)
                // Detail caches: read-heavy, low change rate.
                .withCacheConfiguration("pet:detail:v1", base.entryTtl(Duration.ofMinutes(30)))
                .withCacheConfiguration("product:detail:v1", base.entryTtl(Duration.ofMinutes(30)))
                // Top lists: derived data, refresh more often.
                .withCacheConfiguration("product:top-selling:v1", base.entryTtl(Duration.ofMinutes(10)))
                .withCacheConfiguration("product:top-rated:v1", base.entryTtl(Duration.ofMinutes(10)))
                // Catalogue data: rarely changes.
                .withCacheConfiguration("pet-type:all:v1", base.entryTtl(Duration.ofHours(24)))
                .withCacheConfiguration("pet-type:active:v1", base.entryTtl(Duration.ofHours(24)))
                .withCacheConfiguration("pet-type:detail:v1", base.entryTtl(Duration.ofHours(24)))
                .withCacheConfiguration("breed:all:v1", base.entryTtl(Duration.ofHours(24)))
                .withCacheConfiguration("breed:by-type:v1", base.entryTtl(Duration.ofHours(24)))
                .withCacheConfiguration("breed:detail:v1", base.entryTtl(Duration.ofHours(24)))
                .build();
    }
}
