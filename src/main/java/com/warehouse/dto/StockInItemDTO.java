package com.warehouse.dto;

import lombok.Data;

@Data
public class StockInItemDTO {
    private Long sourceItemId;
    private Long productId;
    private Integer quantity;
    private Long locationId;
}
