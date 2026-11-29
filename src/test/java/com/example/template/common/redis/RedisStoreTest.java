package com.example.template.common.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.template.service.dto.ItemResult;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class RedisStoreTest {

  private static final String KEY = "test:redis-store";
  private static final Duration TTL = Duration.ofMinutes(1);

  @Autowired RedisStore redisStore;
  @Autowired StringRedisTemplate redisTemplate;

  @AfterEach
  void tearDown() {
    redisTemplate.delete(KEY);
  }

  @Test
  @DisplayName("객체를 JSON으로 저장하고 같은 타입으로 다시 읽는다")
  void set_thenGet_returnsSameObject() {
    ItemResult item = new ItemResult(1L, "name", 20, "desc", 5);

    redisStore.set(KEY, item, TTL);

    assertThat(redisStore.get(KEY, ItemResult.class)).contains(item);
    assertThat(redisTemplate.opsForValue().get(KEY)).contains("\"name\":\"name\"");
  }

  @Test
  @DisplayName("저장할 때 TTL을 건다")
  void set_appliesTtl() {
    redisStore.set(KEY, "value", TTL);

    assertThat(redisTemplate.getExpire(KEY)).isPositive().isLessThanOrEqualTo(TTL.toSeconds());
  }

  @Test
  @DisplayName("없는 키를 조회하면 빈 Optional을 반환한다")
  void get_missingKey_returnsEmpty() {
    assertThat(redisStore.get(KEY, String.class)).isEmpty();
  }

  @Test
  @DisplayName("저장된 값을 다른 타입으로 읽을 수 없으면 키를 담은 예외를 던진다")
  void get_incompatibleType_throwsWithKey() {
    redisStore.set(KEY, "not-a-number", TTL);

    assertThatThrownBy(() -> redisStore.get(KEY, Long.class))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining(KEY);
  }

  @Test
  @DisplayName("setIfAbsent는 키가 없을 때만 저장한다")
  void setIfAbsent_onlyWhenKeyMissing() {
    assertThat(redisStore.setIfAbsent(KEY, "first", TTL)).isTrue();
    assertThat(redisStore.setIfAbsent(KEY, "second", TTL)).isFalse();

    assertThat(redisStore.get(KEY, String.class)).contains("first");
    assertThat(redisTemplate.getExpire(KEY)).isPositive();
  }

  @Test
  @DisplayName("delete는 키를 지우고, 지웠는지 여부를 반환한다")
  void delete_removesKey() {
    redisStore.set(KEY, "value", TTL);

    assertThat(redisStore.delete(KEY)).isTrue();
    assertThat(redisStore.hasKey(KEY)).isFalse();
    assertThat(redisStore.delete(KEY)).isFalse();
  }

  @Test
  @DisplayName("expire는 있는 키의 TTL을 바꾸고, 없는 키면 false를 반환한다")
  void expire_changesTtl() {
    redisStore.set(KEY, "value", TTL);
    Duration longerTtl = Duration.ofHours(1);

    assertThat(redisStore.expire(KEY, longerTtl)).isTrue();
    assertThat(redisTemplate.getExpire(KEY)).isGreaterThan(TTL.toSeconds());

    redisTemplate.delete(KEY);
    assertThat(redisStore.expire(KEY, longerTtl)).isFalse();
  }

  @Test
  @DisplayName("TTL이 0 이하이면 키가 만료되지 않거나 바로 사라지므로 거부한다")
  void set_nonPositiveTtl_throws() {
    assertThatThrownBy(() -> redisStore.set(KEY, "value", Duration.ZERO))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> redisStore.setIfAbsent(KEY, "value", Duration.ofSeconds(-1)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(redisStore.hasKey(KEY)).isFalse();
  }

  @Test
  @DisplayName("키가 비어 있으면 거부한다")
  void blankKey_throws() {
    assertThatThrownBy(() -> redisStore.get(" ", String.class))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
