package com.example.template.repository;

import com.example.template.service.dto.ItemResult;
import com.example.template.service.dto.QItemResult;
import com.querydsl.jpa.impl.JPAQueryFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

import static com.example.template.domain.QItem.item;

@Repository
@RequiredArgsConstructor
public class ItemQueryRepository {

  private final JPAQueryFactory queryFactory;

  public List<ItemResult> findAllProjected() {
    return queryFactory
        .select(new QItemResult(item.id, item.name, item.age, item.description, item.stock))
        .from(item)
        .fetch();
  }
}
