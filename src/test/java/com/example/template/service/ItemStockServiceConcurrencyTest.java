package com.example.template.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.template.domain.Item;
import com.example.template.enums.ResponseCodeEnum;
import com.example.template.exception.ApiErrorException;
import com.example.template.repository.ItemRepository;
import com.example.template.service.dto.ItemResult;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

// 실제 Redis(내장 redis-server) 분산락 + H2로, 동시 요청에서도 재고가 정확히 바뀌는지 검증한다.
@SpringBootTest
@ActiveProfiles("test")
class ItemStockServiceConcurrencyTest {

  private static final int REQUEST_COUNT = 100;
  private static final int THREAD_COUNT = 32;
  private static final long TIMEOUT_SECONDS = 30;

  @Autowired ItemStockService itemStockService;
  @Autowired ItemRepository itemRepository;

  @AfterEach
  void cleanUp() {
    itemRepository.deleteAll();
  }

  @Test
  @DisplayName("재고를 늘리면 늘어난 재고를 반환한다")
  void increase_returnsIncreasedStock() {
    Long id = saveItemWithStock(0);

    ItemResult result = itemStockService.increase(id, 5);

    assertThat(result.stock()).isEqualTo(5);
    assertThat(stockOf(id)).isEqualTo(5);
  }

  @Test
  @DisplayName("없는 아이템의 재고를 바꾸면 NOT_FOUND 예외를 던진다")
  void decrease_missingItem_throwsNotFound() {
    assertThatThrownBy(() -> itemStockService.decrease(Long.MAX_VALUE, 1))
        .isInstanceOf(ApiErrorException.class)
        .extracting("responseCodeEnum")
        .isEqualTo(ResponseCodeEnum.NOT_FOUND);
  }

  @Test
  @DisplayName("재고 100개에 동시에 100건을 1개씩 차감하면 재고가 정확히 0이 된다")
  void decrease_concurrentRequests_decreasesExactly() throws Exception {
    Long id = saveItemWithStock(REQUEST_COUNT);

    List<Throwable> failures = runConcurrently(() -> itemStockService.decrease(id, 1));

    assertThat(failures).isEmpty();
    assertThat(stockOf(id)).isZero();
  }

  @Test
  @DisplayName("재고 50개에 동시에 100건이 들어오면 50건만 성공하고 나머지는 OUT_OF_STOCK이다")
  void decrease_moreRequestsThanStock_neverGoesNegative() throws Exception {
    int stock = REQUEST_COUNT / 2;
    Long id = saveItemWithStock(stock);

    List<Throwable> failures = runConcurrently(() -> itemStockService.decrease(id, 1));

    assertThat(failures).hasSize(REQUEST_COUNT - stock)
        .allSatisfy(failure -> assertThat(failure)
            .isInstanceOf(ApiErrorException.class)
            .extracting("responseCodeEnum")
            .isEqualTo(ResponseCodeEnum.OUT_OF_STOCK));
    assertThat(stockOf(id)).isZero();
  }

  private Long saveItemWithStock(int stock) {
    Item item = Item.of("볼펜", 3, "파란색 볼펜");
    item.increaseStock(stock);
    return itemRepository.save(item).getId();
  }

  private int stockOf(Long id) {
    return itemRepository.findById(id).orElseThrow().getStock();
  }

  // 모든 스레드를 출발선에 세운 뒤 한 번에 출발시켜 최대한 겹치게 실행하고, 실패한 예외만 모아 반환한다.
  private static List<Throwable> runConcurrently(Runnable request) throws Exception {
    CountDownLatch startGate = new CountDownLatch(1);
    List<Future<?>> futures = new ArrayList<>();
    try (ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT)) {
      for (int i = 0; i < REQUEST_COUNT; i++) {
        futures.add(executor.submit(() -> {
          startGate.await();
          request.run();
          return null;
        }));
      }
      startGate.countDown();

      List<Throwable> failures = new ArrayList<>();
      for (Future<?> future : futures) {
        try {
          future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
          failures.add(e.getCause());
        }
      }
      return failures;
    }
  }
}
