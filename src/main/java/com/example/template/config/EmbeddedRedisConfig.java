package com.example.template.config;

import java.io.IOException;
import java.net.ServerSocket;
import org.springframework.boot.data.redis.autoconfigure.DataRedisConnectionDetails;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import redis.embedded.RedisServer;

// local/test 프로필에서 H2처럼 Docker 없이 Redis를 쓰기 위한 설정.
// embedded-redis 라이브러리에 들어 있는 redis-server(6.2) 실행 파일을 자식 프로세스로 띄운다.
// 운영 Redis(8.x)와 버전이 다르므로, 버전에 민감한 기능은 실제 Redis에서 따로 확인해야 한다.
@Configuration(proxyBeanMethods = false)
@Profile({"local", "test"})
public class EmbeddedRedisConfig {

  private static final String HOST = "127.0.0.1";

  // 6379가 이미 쓰이고 있어도 충돌하지 않도록 빈 포트를 쓴다.
  // 테스트에서 Spring 컨텍스트가 여러 개 떠도 컨텍스트마다 서버가 따로 뜬다.
  @Bean(destroyMethod = "stop")
  RedisServer embeddedRedisServer() throws IOException {
    RedisServer server = RedisServer.newRedisServer()
        .bind(HOST)
        .port(findFreePort())
        // 기본 설정은 종료할 때 dump.rdb를 작업 디렉터리에 남기므로 저장을 끈다.
        .setting("save \"\"")
        .setting("appendonly no")
        .build();
    server.start();
    return server;
  }

  // Boot는 DataRedisConnectionDetails 빈이 있으면 spring.data.redis.* 대신 이 값을 쓴다.
  // Lettuce와 RedissonConfig가 모두 이 빈을 받으므로, 서버가 먼저 뜬 뒤에 연결한다.
  @Bean
  DataRedisConnectionDetails embeddedRedisConnectionDetails(RedisServer embeddedRedisServer) {
    int port = embeddedRedisServer.ports().getFirst();
    return new DataRedisConnectionDetails() {
      @Override
      public Standalone getStandalone() {
        return Standalone.of(HOST, port);
      }
    };
  }

  private static int findFreePort() throws IOException {
    try (ServerSocket socket = new ServerSocket(0)) {
      return socket.getLocalPort();
    }
  }
}
