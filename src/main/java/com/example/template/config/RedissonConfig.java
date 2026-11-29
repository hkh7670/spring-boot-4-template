package com.example.template.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.boot.data.redis.autoconfigure.DataRedisConnectionDetails;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

// Redisson은 분산락 용도로만 쓴다. 캐시 등 일반 Redis 접근은 Spring Data Redis(Lettuce)가 담당한다.
// 접속 정보는 Boot의 DataRedisConnectionDetails에서 가져와서, spring.data.redis 설정과
// local/test의 내장 Redis(EmbeddedRedisConfig)를 Lettuce와 똑같이 따른다.
@Configuration(proxyBeanMethods = false)
public class RedissonConfig {

  private static final String REDIS_ADDRESS_FORMAT = "redis://%s:%d";

  @Bean(destroyMethod = "shutdown")
  public RedissonClient redissonClient(DataRedisConnectionDetails connectionDetails) {
    validateStandalone(connectionDetails);
    DataRedisConnectionDetails.Standalone standalone = connectionDetails.getStandalone();

    // Redisson 4부터 인증 정보는 서버별 설정이 아니라 Config에 둔다(서버별 setter는 deprecated).
    // 환경변수 기본값(${...:})으로 빈 문자열이 들어오면 빈 값으로 AUTH를 보내므로 값이 있을 때만 설정한다.
    Config config = new Config();
    if (StringUtils.hasText(connectionDetails.getUsername())) {
      config.setUsername(connectionDetails.getUsername());
    }
    if (StringUtils.hasText(connectionDetails.getPassword())) {
      config.setPassword(connectionDetails.getPassword());
    }
    config.useSingleServer()
        .setAddress(REDIS_ADDRESS_FORMAT.formatted(standalone.getHost(), standalone.getPort()))
        .setDatabase(standalone.getDatabase());
    return Redisson.create(config);
  }

  // 지원하지 않는 구성을 조용히 standalone으로 붙이면 다른 노드에 락을 잡게 되므로 기동 시점에 실패시킨다.
  // sentinel/cluster/SSL이 필요해지면 Config.useSentinelServers()/useClusterServers()로 확장한다.
  private static void validateStandalone(DataRedisConnectionDetails connectionDetails) {
    boolean unsupported = connectionDetails.getSentinel() != null
        || connectionDetails.getCluster() != null
        || connectionDetails.getMasterReplica() != null
        || connectionDetails.getSslBundle() != null;
    if (unsupported) {
      throw new IllegalStateException(
          "RedissonConfig는 SSL 없는 standalone Redis만 지원합니다. sentinel/cluster/SSL 설정을 확인하세요."
      );
    }
  }
}
