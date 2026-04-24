package com.warehouse.vo;

import lombok.Data;

@Data
public class StockOutItemVO {
    private Long id;
    private Long sourceItemId;
    private Long productId;
    private String productName;
    private String skuCode;
    private String spec;
    private String unit;
    private Integer quantity;
    private Long locationId;
    private String locationCode;
}
