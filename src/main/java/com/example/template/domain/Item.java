package com.example.template.domain;

import com.example.template.common.domain.BaseTimeEntity;
import com.example.template.enums.ResponseCodeEnum;
import com.example.template.exception.ApiErrorException;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@Table(name = "items")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Item extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "name", comment = "이름")
  private String name;

  @Column(name = "age", comment = "나이")
  private Integer age;

  @Column(name = "description", comment = "요약")
  private String description;

  // 재고는 생성/수정 API로 바꾸지 않고, 분산락이 걸린 ItemStockService를 통해서만 바뀐다.
  @Column(name = "stock", nullable = false, comment = "재고")
  private int stock;

  @Builder(access = AccessLevel.PRIVATE)
  private Item(String name, Integer age, String description) {
    this.name = name;
    this.age = age;
    this.description = description;
  }

  public static Item of(String name, Integer age, String description) {
    return Item.builder()
        .name(name)
        .age(age)
        .description(description)
        .build();
  }

  public void updateName(String name) {
    this.name = name;
  }

  public void updateAge(Integer age) {
    this.age = age;
  }

  public void updateDescription(String description) {
    this.description = description;
  }

  public void increaseStock(int quantity) {
    this.stock += quantity;
  }

  public void decreaseStock(int quantity) {
    if (stock < quantity) {
      throw new ApiErrorException(ResponseCodeEnum.OUT_OF_STOCK);
    }
    this.stock -= quantity;
  }
}
