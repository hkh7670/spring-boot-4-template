package com.example.template.service;

import static com.example.template.config.RedisCacheConfig.ITEM_CACHE;

import com.example.template.common.lock.DistributedLock;
import com.example.template.domain.Item;
import com.example.template.enums.ResponseCodeEnum;
import com.example.template.exception.ApiErrorException;
import com.example.template.repository.ItemRepository;
import com.example.template.service.dto.ItemResult;
import java.time.Duration;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

// 재고 변경 전용 서비스. 같은 아이템의 재고 변경은 분산락으로 한 번에 하나씩만 처리한다.
//
// 순서가 중요하다: 락 획득 → 트랜잭션 시작 → 커밋 → 락 해제.
// @Transactional을 쓰면 트랜잭션 안에서 락을 잡게 되어 커밋 전에 락이 풀리므로,
// 클래스/메서드에 @Transactional을 두지 않고 락 안에서 TransactionTemplate으로 트랜잭션을 연다.
// 캐시는 메서드가 끝난 뒤(이미 커밋된 뒤) 비운다.
@Service
@RequiredArgsConstructor
public class ItemStockService {

  private static final String LOCK_KEY_PREFIX = "item:";
  private static final Duration LOCK_WAIT_TIME = Duration.ofSeconds(5);

  private final DistributedLock distributedLock;
  private final TransactionTemplate transactionTemplate;
  private final ItemRepository itemRepository;

  @CacheEvict(cacheNames = ITEM_CACHE, key = "#id")
  public ItemResult increase(Long id, int quantity) {
    return changeStock(id, item -> item.increaseStock(quantity));
  }

  @CacheEvict(cacheNames = ITEM_CACHE, key = "#id")
  public ItemResult decrease(Long id, int quantity) {
    return changeStock(id, item -> item.decreaseStock(quantity));
  }

  private ItemResult changeStock(Long id, Consumer<Item> stockChange) {
    return distributedLock.execute(
        LOCK_KEY_PREFIX + id,
        LOCK_WAIT_TIME,
        () -> transactionTemplate.execute(status -> {
          Item item = itemRepository.findById(id)
              .orElseThrow(() -> new ApiErrorException(ResponseCodeEnum.NOT_FOUND));
          stockChange.accept(item);
          return ItemResult.from(item);
        })
    );
  }
}
