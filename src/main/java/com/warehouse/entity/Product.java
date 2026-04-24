package com.warehouse.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class Product {
    private Long id;
    private String skuCode;
    private String barcode;
    private String productName;
    private String categoryName;
    private String brandName;
    private String spec;
    private String unit;
    private BigDecimal salePrice;
    private BigDecimal purchasePrice;
    private Integer safeStock;
    private Integer status;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    private Integer inventoryRecordCount;
    private Integer warehouseCount;
    private Integer locationCount;
    private Integer stockNum;
    private Integer lockedNum;
    private Integer availableNum;
    private Integer inboundTotal;
    private Integer outboundTotal;
    private LocalDateTime lastFlowTime;
    private String stockStatus;
}
