package com.warehouse.entity;

import lombok.Data;

@Data
public class StockOutItem {
    private Long id;
    private Long stockOutId;
    private Long sourceItemId;
    private Long productId;
    private String productName;
    private String skuCode;
    private String spec;
    private String unit;
    private Integer quantity;
    private Long locationId;
}
