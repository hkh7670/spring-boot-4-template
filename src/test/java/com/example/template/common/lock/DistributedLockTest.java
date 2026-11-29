package com.example.template.common.lock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.template.enums.ResponseCodeEnum;
import com.example.template.exception.ApiErrorException;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class DistributedLockTest {

  private static final Duration WAIT_TIME = Duration.ofSeconds(3);
  private static final Duration SHORT_WAIT_TIME = Duration.ofMillis(200);
  private static final long LATCH_TIMEOUT_SECONDS = 5;
  private static final long POLL_INTERVAL_MILLIS = 10;

  @Autowired DistributedLock distributedLock;
  @Autowired RedissonClient redissonClient;

  @Test
  @DisplayName("작업 결과를 그대로 반환하고, 끝나면 락을 해제한다")
  void execute_returnsResultAndReleasesLock() {
    String result = distributedLock.execute("test:result", WAIT_TIME, () -> "done");

    assertThat(result).isEqualTo("done");
    assertThat(redissonClient.getLock("lock:test:result").isLocked()).isFalse();
  }

  @Test
  @DisplayName("작업이 예외를 던져도 락을 해제한다")
  void execute_whenTaskThrows_releasesLock() {
    assertThatThrownBy(() -> distributedLock.execute("test:throw", WAIT_TIME, () -> {
      throw new IllegalStateException("boom");
    })).isInstanceOf(IllegalStateException.class);

    assertThat(redissonClient.getLock("lock:test:throw").isLocked()).isFalse();
  }

  @Test
  @DisplayName("다른 스레드가 같은 키의 락을 잡고 있으면 대기 시간 후 LOCK_ACQUISITION_FAILED를 던진다")
  void execute_whenLockHeldByOther_throwsLockAcquisitionFailed() throws Exception {
    String key = "test:held";
    CountDownLatch acquired = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);

    try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
      Future<?> holder = executor.submit(() -> distributedLock.execute(key, WAIT_TIME, () -> {
        acquired.countDown();
        awaitQuietly(release);
        return null;
      }));
      assertThat(acquired.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

      assertThatThrownBy(() -> distributedLock.execute(key, SHORT_WAIT_TIME, () -> "never"))
          .isInstanceOf(ApiErrorException.class)
          .extracting("responseCodeEnum")
          .isEqualTo(ResponseCodeEnum.LOCK_ACQUISITION_FAILED);

      release.countDown();
      holder.get(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }
  }

  @Test
  @DisplayName("락을 기다리는 중 인터럽트되면 interrupt 플래그를 유지한 채 IllegalStateException을 던진다")
  void execute_whenInterruptedWhileWaiting_restoresInterruptFlag() throws Exception {
    String key = "test:interrupt";
    CountDownLatch acquired = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    AtomicReference<Throwable> thrown = new AtomicReference<>();
    AtomicBoolean interruptFlagKept = new AtomicBoolean();

    try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
      Future<?> holder = executor.submit(() -> distributedLock.execute(key, WAIT_TIME, () -> {
        acquired.countDown();
        awaitQuietly(release);
        return null;
      }));
      assertThat(acquired.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

      Thread waiter = Thread.ofPlatform().start(() -> {
        try {
          distributedLock.execute(key, Duration.ofSeconds(LATCH_TIMEOUT_SECONDS), () -> "never");
        } catch (RuntimeException e) {
          thrown.set(e);
          interruptFlagKept.set(Thread.currentThread().isInterrupted());
        }
      });
      awaitTimedWaiting(waiter);
      waiter.interrupt();
      waiter.join(TimeUnit.SECONDS.toMillis(LATCH_TIMEOUT_SECONDS));

      assertThat(thrown.get())
          .isInstanceOf(IllegalStateException.class)
          .hasCauseInstanceOf(InterruptedException.class);
      assertThat(interruptFlagKept).isTrue();

      release.countDown();
      holder.get(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }
  }

  // 락 해제 알림을 기다리는 시점(시간 제한 대기)에 들어갈 때까지 기다린다.
  private static void awaitTimedWaiting(Thread thread) throws InterruptedException {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(LATCH_TIMEOUT_SECONDS);
    while (thread.getState() != Thread.State.TIMED_WAITING) {
      assertThat(System.nanoTime()).as("대기 상태 진입 시간 초과").isLessThan(deadline);
      Thread.sleep(POLL_INTERVAL_MILLIS);
    }
  }

  private static void awaitQuietly(CountDownLatch latch) {
    try {
      latch.await(LATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }
}
