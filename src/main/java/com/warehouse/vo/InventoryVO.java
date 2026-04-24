package com.warehouse.vo;

import lombok.Data;

@Data
public class InventoryVO {
    private Long id;
    private Long productId;
    private String productName;
    private String skuCode;
    private Long warehouseId;
    private String warehouseName;
    private Long locationId;
    private String locationCode;
    private Integer stockNum;
    private Integer lockedNum;
    private Integer availableNum;
    private String updateTime;
}
