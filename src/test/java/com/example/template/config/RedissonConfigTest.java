package com.example.template.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.redis.autoconfigure.DataRedisConnectionDetails;

class RedissonConfigTest {

  private final RedissonConfig redissonConfig = new RedissonConfig();

  @Test
  @DisplayName("cluster 설정이 있으면 standalone으로 붙지 않고 기동을 실패시킨다")
  void redissonClient_clusterConfigured_failsFast() {
    DataRedisConnectionDetails clusterDetails = new DataRedisConnectionDetails() {
      @Override
      public Cluster getCluster() {
        return () -> List.of(new DataRedisConnectionDetails.Node("localhost", 7000));
      }
    };

    assertThatThrownBy(() -> redissonConfig.redissonClient(clusterDetails))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("standalone");
  }
}
