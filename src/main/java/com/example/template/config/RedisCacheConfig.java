package com.example.template.config;

import com.example.template.service.dto.ItemResult;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

// Redis 캐시 설정. TTL/null 캐시 여부 같은 공통 값은 application.yml의 spring.cache.redis.*에 두고,
// 여기서는 쓰기 방식, 트랜잭션 연동, 캐시별 값 직렬화만 정한다.
@EnableCaching
@Configuration(proxyBeanMethods = false)
public class RedisCacheConfig {

  public static final String ITEM_CACHE = "item";

  @Bean
  RedisCacheManagerBuilderCustomizer redisCacheManagerBuilderCustomizer(
      RedisConnectionFactory connectionFactory
  ) {
    return builder -> builder
        // Spring Data Redis 4부터 Lettuce에서는 put/evict를 비동기로 보내서, evict 직후 조회에
        // 이전 값이 보일 수 있다. 재고처럼 바뀐 값이 바로 보여야 하므로 즉시 쓰기로 바꾼다.
        .cacheWriter(RedisCacheWriter.create(connectionFactory, writer -> writer.immediateWrites()))
        // @Transactional 안에서 일어난 캐시 저장/삭제를 커밋 이후로 미룬다.
        // 커밋 전에 캐시를 비우면, 그 사이 다른 요청이 커밋 전 값을 다시 캐시할 수 있다.
        .transactionAware()
        .withCacheConfiguration(
            ITEM_CACHE, jsonValues(builder.cacheDefaults(), ItemResult.class)
        );
  }

  // Boot 기본값은 JDK 직렬화라 Serializable이 필요하고 Redis에서 내용을 읽을 수 없어서,
  // 캐시별로 타입을 지정한 JSON 직렬화를 쓴다. TTL 등 나머지는 yml 기본 설정을 그대로 따른다.
  private static RedisCacheConfiguration jsonValues(
      RedisCacheConfiguration defaults, Class<?> type
  ) {
    return defaults.serializeValuesWith(
        SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(type))
    );
  }
}
