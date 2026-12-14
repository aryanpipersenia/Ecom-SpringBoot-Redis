package com.kodekerdos.ecommerce.config;

import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.time.Duration;

/**
 * Redis / caching configuration.
 *
 * <p>This project uses Redis in TWO ways so you can see both:</p>
 *
 * <ol>
 *   <li><b>Manually</b> via {@code StringRedisTemplate} in
 *       {@code ProductServiceWithCache} — we control the keys, TTL and JSON
 *       ourselves. This is the clearest way to understand cache-aside.</li>
 *
 *   <li><b>Declaratively</b> via Spring's cache annotations
 *       ({@code @Cacheable}, {@code @CacheEvict}, ...). {@link #cacheManager}
 *       plus {@link EnableCaching} wire that up. The commented {@code @Cacheable}
 *       examples in the services show how a method would use it.</li>
 * </ol>
 *
 * <p>Note: {@code StringRedisTemplate} and {@code RedisTemplate} are already
 * auto-configured by Spring Boot from {@code spring.data.redis.*} in
 * application.yml. We only add a couple of custom beans below.</p>
 */
@Configuration
@EnableCaching // turns on the @Cacheable / @CacheEvict machinery
public class RedisConfig {

    /**
     * A generic RedisTemplate that stores VALUES as JSON.
     *
     * <p>Keys are plain strings (so they are readable in the redis-cli), values
     * are JSON produced by Jackson. The default RedisTemplate uses JDK binary
     * serialization, which produces unreadable values and is fragile across
     * versions — JSON is much friendlier for learning.</p>
     */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory,
                                                       ObjectMapper objectMapper) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);

        StringRedisSerializer keySerializer = new StringRedisSerializer();
        GenericJackson2JsonRedisSerializer valueSerializer =
                new GenericJackson2JsonRedisSerializer(objectMapper);

        template.setKeySerializer(keySerializer);
        template.setHashKeySerializer(keySerializer);
        template.setValueSerializer(valueSerializer);
        template.setHashValueSerializer(valueSerializer);
        template.afterPropertiesSet();
        return template;
    }

    /**
     * Backs the annotation-based caching ({@code @Cacheable}).
     *
     * <p>Every cache entry gets a default TTL of 10 minutes and is stored as
     * JSON. {@code @EnableCaching} above activates the caching proxy.</p>
     */
    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        RedisCacheConfiguration defaults = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(10))
                .disableCachingNullValues()
                .serializeKeysWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(new GenericJackson2JsonRedisSerializer()));

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(defaults)
                .build();
    }
}
