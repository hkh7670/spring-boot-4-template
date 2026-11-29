package com.example.template.service;

import static com.example.template.config.RedisCacheConfig.ITEM_CACHE;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.template.domain.Item;
import com.example.template.repository.ItemRepository;
import com.example.template.service.dto.ItemCommand;
import com.example.template.service.dto.ItemResult;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;

// 실제 Redis(내장 redis-server)에 단건 조회 결과가 캐시되고, 값이 바뀌면 비워지는지 검증한다.
@SpringBootTest
@ActiveProfiles("test")
class ItemCacheTest {

  @Autowired ItemService itemService;
  @Autowired ItemStockService itemStockService;
  @Autowired ItemRepository itemRepository;
  @Autowired CacheManager cacheManager;
  @Autowired StringRedisTemplate redisTemplate;

  @AfterEach
  void cleanUp() {
    itemRepository.deleteAll();
    itemCache().clear();
  }

  @Test
  @DisplayName("단건 조회 결과를 item::{id} 키에 JSON으로 캐시한다")
  void findById_cachesResultAsJson() {
    Long id = saveItem();

    ItemResult result = itemService.findById(id);

    assertThat(itemCache().get(id, ItemResult.class)).isEqualTo(result);
    assertThat(redisTemplate.opsForValue().get("item::" + id)).contains("\"name\":\"볼펜\"");
    assertThat(redisTemplate.getExpire("item::" + id)).isPositive();
  }

  @Test
  @DisplayName("재고가 바뀌면 캐시를 비워, 다음 조회에서 바뀐 재고를 읽는다")
  void stockChange_evictsCache() {
    Long id = saveItem();
    itemService.findById(id);

    itemStockService.increase(id, 3);

    assertThat(itemCache().get(id)).isNull();
    assertThat(itemService.findById(id).stock()).isEqualTo(3);
  }

  @Test
  @DisplayName("수정하면 캐시를 비운다")
  void update_evictsCache() {
    Long id = saveItem();
    itemService.findById(id);

    itemService.update(id, ItemCommand.of("연필", 5, "빨간색 연필"));

    assertThat(itemCache().get(id)).isNull();
    assertThat(itemService.findById(id).name()).isEqualTo("연필");
  }

  @Test
  @DisplayName("삭제하면 캐시를 비운다")
  void delete_evictsCache() {
    Long id = saveItem();
    itemService.findById(id);

    itemService.delete(id);

    assertThat(itemCache().get(id)).isNull();
  }

  private Long saveItem() {
    return itemRepository.save(Item.of("볼펜", 3, "파란색 볼펜")).getId();
  }

  private Cache itemCache() {
    return Objects.requireNonNull(cacheManager.getCache(ITEM_CACHE));
  }
}
