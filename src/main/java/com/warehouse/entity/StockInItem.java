package com.warehouse.entity;

import lombok.Data;

@Data
public class StockInItem {
    private Long id;
    private Long stockInId;
    private Long sourceItemId;
    private Long productId;
    private String productName;
    private String skuCode;
    private String spec;
    private String unit;
    private Integer quantity;
    private Long locationId;
}
