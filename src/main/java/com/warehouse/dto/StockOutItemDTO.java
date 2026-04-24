package com.warehouse.dto;

import lombok.Data;

@Data
public class StockOutItemDTO {
    private Long sourceItemId;
    private Long productId;
    private Integer quantity;
    private Long locationId;
}
