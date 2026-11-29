package com.example.template.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Schema(description = "재고 증가/차감 요청")
public record ItemStockRequest(
    @Schema(description = "변경할 수량 (1 이상)", example = "1") @NotNull @Positive Integer quantity
) {
}
