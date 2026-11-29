package com.example.template.common.redis;

import java.time.Duration;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

// Redis에 값을 키 단위로 저장하고 조회하는 공통 클래스.
// 값은 JSON 문자열로 저장해서 redis-cli로도 내용을 읽을 수 있고, 조회할 때 지정한 타입으로 되돌린다.
// 키는 "도메인:용도:id"처럼 콜론으로 구분해 짓는다(예: "auth:refresh-token:1").
//
// 쓰는 메서드는 모두 TTL을 받는다. TTL 없는 키는 지워지지 않고 쌓여서 메모리를 계속 차지하기 때문이다.
// 단건 조회 캐시는 이 클래스 대신 @Cacheable(RedisCacheConfig)을 쓴다.
@Component
@RequiredArgsConstructor
public class RedisStore {

  private final StringRedisTemplate redisTemplate;
  private final JsonMapper jsonMapper;

  public void set(String key, Object value, Duration ttl) {
    validateKey(key);
    validateTtl(ttl);
    redisTemplate.opsForValue().set(key, jsonMapper.writeValueAsString(value), ttl);
  }

  // 키가 없을 때만 저장한다(SET NX). 중복 요청 차단처럼 "처음 한 번"만 통과시킬 때 쓴다.
  // 저장했으면 true, 이미 키가 있어서 저장하지 않았으면 false.
  public boolean setIfAbsent(String key, Object value, Duration ttl) {
    validateKey(key);
    validateTtl(ttl);
    String json = jsonMapper.writeValueAsString(value);
    return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key, json, ttl));
  }

  public <T> Optional<T> get(String key, Class<T> type) {
    validateKey(key);
    String json = redisTemplate.opsForValue().get(key);
    if (json == null) {
      return Optional.empty();
    }
    try {
      return Optional.of(jsonMapper.readValue(json, type));
    } catch (JacksonException e) {
      // 저장할 때와 다른 타입으로 읽으려 한 경우다. 어떤 키인지 알 수 있게 감싸서 던진다.
      throw new IllegalStateException(
          "Redis 값을 %s 타입으로 읽을 수 없습니다. key=%s".formatted(type.getSimpleName(), key), e
      );
    }
  }

  public boolean hasKey(String key) {
    validateKey(key);
    return Boolean.TRUE.equals(redisTemplate.hasKey(key));
  }

  // 키를 지웠으면 true, 원래 없던 키면 false.
  public boolean delete(String key) {
    validateKey(key);
    return Boolean.TRUE.equals(redisTemplate.delete(key));
  }

  // 이미 있는 키의 TTL을 바꾼다. 키가 없으면 false.
  public boolean expire(String key, Duration ttl) {
    validateKey(key);
    validateTtl(ttl);
    return Boolean.TRUE.equals(redisTemplate.expire(key, ttl));
  }

  private static void validateKey(String key) {
    Assert.hasText(key, "Redis 키는 비어 있을 수 없습니다.");
  }

  // 0 이하의 TTL은 Redis가 오류를 내거나(SET) 키를 바로 지우므로(EXPIRE) 양수만 허용한다.
  private static void validateTtl(Duration ttl) {
    Assert.isTrue(ttl != null && ttl.isPositive(), "TTL은 0보다 커야 합니다. ttl=" + ttl);
  }
}
