package com.warehouse.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProductDTO {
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
}
