package com.example.template.controller;

import com.example.template.common.dto.CommonResponse;
import com.example.template.common.dto.ResponseHandler;
import com.example.template.controller.dto.ItemListResponse;
import com.example.template.controller.dto.ItemRequest;
import com.example.template.controller.dto.ItemResponse;
import com.example.template.controller.dto.ItemStockRequest;
import com.example.template.service.ItemService;
import com.example.template.service.ItemStockService;
import com.example.template.service.dto.ItemCommand;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Item", description = "아이템 CRUD API")
@RestController
@RequestMapping("/api/items")
@RequiredArgsConstructor
public class ItemController {

  private final ItemService itemService;
  private final ItemStockService itemStockService;

  @Operation(summary = "아이템 목록 조회", description = "전체 아이템 목록을 조회합니다.")
  @ApiResponse(responseCode = "200", description = "조회 성공")
  @GetMapping
  public ResponseEntity<CommonResponse<ItemListResponse>> findAll() {
    return ResponseHandler.ok(ItemListResponse.from(itemService.findAll()));
  }

  @Operation(summary = "아이템 단건 조회", description = "id로 아이템 하나를 조회합니다.")
  @ApiResponse(responseCode = "200", description = "조회 성공")
  @ApiResponse(
      responseCode = "404",
      description = "아이템이 존재하지 않음 (resultCode: 1000)",
      content = @Content(schema = @Schema(implementation = CommonResponse.class))
  )
  @GetMapping("/{id}")
  public ResponseEntity<CommonResponse<ItemResponse>> findById(
      @Parameter(description = "아이템 id", example = "1") @PathVariable Long id
  ) {
    return ResponseHandler.ok(ItemResponse.from(itemService.findById(id)));
  }

  @Operation(summary = "아이템 생성", description = "새 아이템을 생성합니다.")
  @ApiResponse(responseCode = "201", description = "생성 성공")
  @PostMapping
  public ResponseEntity<CommonResponse<ItemResponse>> create(
      @Valid @RequestBody ItemRequest request
  ) {
    ItemCommand command = ItemCommand.of(request.name(), request.age(), request.description());
    return ResponseHandler.created(ItemResponse.from(itemService.create(command)));
  }

  @Operation(summary = "아이템 수정", description = "id에 해당하는 아이템의 모든 값을 요청 값으로 바꿉니다.")
  @ApiResponse(responseCode = "200", description = "수정 성공")
  @ApiResponse(
      responseCode = "404",
      description = "아이템이 존재하지 않음 (resultCode: 1000)",
      content = @Content(schema = @Schema(implementation = CommonResponse.class))
  )
  @PutMapping("/{id}")
  public ResponseEntity<CommonResponse<ItemResponse>> update(
      @Parameter(description = "아이템 id", example = "1") @PathVariable Long id,
      @Valid @RequestBody ItemRequest request
  ) {
    ItemCommand command = ItemCommand.of(request.name(), request.age(), request.description());
    return ResponseHandler.ok(ItemResponse.from(itemService.update(id, command)));
  }

  @Operation(summary = "아이템 삭제", description = "id에 해당하는 아이템을 삭제합니다.")
  @ApiResponse(responseCode = "204", description = "삭제 성공 (응답 본문 없음)")
  @ApiResponse(
      responseCode = "404",
      description = "아이템이 존재하지 않음 (resultCode: 1000)",
      content = @Content(schema = @Schema(implementation = CommonResponse.class))
  )
  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(
      @Parameter(description = "아이템 id", example = "1") @PathVariable Long id
  ) {
    itemService.delete(id);
    return ResponseEntity.noContent().build();
  }

  @Operation(
      summary = "재고 증가",
      description = "아이템 재고를 요청 수량만큼 늘립니다. 같은 아이템의 재고 변경은 분산락으로 순서대로 처리합니다."
  )
  @ApiResponse(responseCode = "200", description = "증가 성공")
  @ApiResponse(
      responseCode = "404",
      description = "아이템이 존재하지 않음 (resultCode: 1000)",
      content = @Content(schema = @Schema(implementation = CommonResponse.class))
  )
  @ApiResponse(
      responseCode = "409",
      description = "다른 요청이 재고를 변경 중이라 락을 얻지 못함 (resultCode: 1002)",
      content = @Content(schema = @Schema(implementation = CommonResponse.class))
  )
  @PostMapping("/{id}/stock/increase")
  public ResponseEntity<CommonResponse<ItemResponse>> increaseStock(
      @Parameter(description = "아이템 id", example = "1") @PathVariable Long id,
      @Valid @RequestBody ItemStockRequest request
  ) {
    return ResponseHandler.ok(ItemResponse.from(itemStockService.increase(id, request.quantity())));
  }

  @Operation(
      summary = "재고 차감",
      description = "아이템 재고를 요청 수량만큼 줄입니다. 같은 아이템의 재고 변경은 분산락으로 순서대로 처리합니다."
  )
  @ApiResponse(responseCode = "200", description = "차감 성공")
  @ApiResponse(
      responseCode = "404",
      description = "아이템이 존재하지 않음 (resultCode: 1000)",
      content = @Content(schema = @Schema(implementation = CommonResponse.class))
  )
  @ApiResponse(
      responseCode = "409",
      description = "재고 부족 (resultCode: 1001) 또는 락 획득 실패 (resultCode: 1002)",
      content = @Content(schema = @Schema(implementation = CommonResponse.class))
  )
  @PostMapping("/{id}/stock/decrease")
  public ResponseEntity<CommonResponse<ItemResponse>> decreaseStock(
      @Parameter(description = "아이템 id", example = "1") @PathVariable Long id,
      @Valid @RequestBody ItemStockRequest request
  ) {
    return ResponseHandler.ok(ItemResponse.from(itemStockService.decrease(id, request.quantity())));
  }
}
