package com.warehouse.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StockOutItemDTO {
    private Long sourceItemId;
    @NotNull(message = "商品ID不能为空")
    private Long productId;
    @NotNull(message = "数量不能为空")
    private Integer quantity;
    private Long locationId;
}
