package com.example.template.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.template.enums.ResponseCodeEnum;
import com.example.template.exception.ApiErrorException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ItemTest {

  @Test
  @DisplayName("새로 만든 아이템의 재고는 0이다")
  void of_newItem_hasZeroStock() {
    Item item = Item.of("볼펜", 3, "파란색 볼펜");

    assertThat(item.getStock()).isZero();
  }

  @Test
  @DisplayName("재고를 늘리면 요청한 수량만큼 증가한다")
  void increaseStock_addsQuantity() {
    Item item = Item.of("볼펜", 3, "파란색 볼펜");

    item.increaseStock(10);

    assertThat(item.getStock()).isEqualTo(10);
  }

  @Test
  @DisplayName("재고가 충분하면 요청한 수량만큼 차감한다")
  void decreaseStock_enoughStock_subtractsQuantity() {
    Item item = Item.of("볼펜", 3, "파란색 볼펜");
    item.increaseStock(10);

    item.decreaseStock(10);

    assertThat(item.getStock()).isZero();
  }

  @Test
  @DisplayName("재고보다 많이 차감하면 OUT_OF_STOCK 예외를 던지고 재고는 그대로다")
  void decreaseStock_notEnoughStock_throwsOutOfStock() {
    Item item = Item.of("볼펜", 3, "파란색 볼펜");
    item.increaseStock(1);

    assertThatThrownBy(() -> item.decreaseStock(2))
        .isInstanceOf(ApiErrorException.class)
        .extracting("responseCodeEnum")
        .isEqualTo(ResponseCodeEnum.OUT_OF_STOCK);
    assertThat(item.getStock()).isEqualTo(1);
  }
}
