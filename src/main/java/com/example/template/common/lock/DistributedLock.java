package com.example.template.common.lock;

import com.example.template.enums.ResponseCodeEnum;
import com.example.template.exception.ApiErrorException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

// Redisson 기반 분산락 실행기. 같은 키로 들어온 작업을 여러 서버에 걸쳐 한 번에 하나씩만 실행한다.
//
// 사용 시 주의: 락은 트랜잭션 바깥에서 잡아야 한다.
// 트랜잭션 안에서 락을 잡으면 커밋 전에 락이 풀려, 다음 요청이 커밋되지 않은 이전 값을 읽는다.
// 그래서 호출하는 쪽은 task 안에서 TransactionTemplate 등으로 트랜잭션을 연다(ItemStockService 참고).
@Slf4j
@Component
@RequiredArgsConstructor
public class DistributedLock {

  private static final String KEY_PREFIX = "lock:";

  private final RedissonClient redissonClient;

  // waitTime 동안 락 획득을 기다리고, 실패하면 LOCK_ACQUISITION_FAILED를 던진다.
  // 보유 시간(leaseTime)은 지정하지 않아 Redisson watchdog이 작업이 끝날 때까지 만료를 연장한다.
  // 프로세스가 죽으면 연장이 멈춰 lockWatchdogTimeout(기본 30초) 뒤 자동으로 풀린다.
  public <T> T execute(String key, Duration waitTime, Supplier<T> task) {
    RLock lock = redissonClient.getLock(KEY_PREFIX + key);
    acquire(lock, waitTime);
    try {
      return task.get();
    } finally {
      // 자기가 잡은 락만 해제한다. 다른 스레드의 락을 풀면 상호 배제가 깨진다.
      if (lock.isHeldByCurrentThread()) {
        lock.unlock();
      }
    }
  }

  private static void acquire(RLock lock, Duration waitTime) {
    try {
      if (!lock.tryLock(waitTime.toMillis(), TimeUnit.MILLISECONDS)) {
        log.warn("분산락 획득 실패 key={} waitTime={}", lock.getName(), waitTime);
        throw new ApiErrorException(ResponseCodeEnum.LOCK_ACQUISITION_FAILED);
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("분산락 대기 중 인터럽트 key=" + lock.getName(), e);
    }
  }
}
