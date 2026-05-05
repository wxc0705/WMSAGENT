package com.warehouse.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProductDTO {
    private Long id;
    @NotBlank(message = "SKU编码不能为空")
    private String skuCode;
    private String barcode;
    @NotBlank(message = "商品名称不能为空")
    private String productName;
    private String categoryName;
    private String brandName;
    private String spec;
    private String unit;
    @NotNull(message = "售价不能为空")
    private BigDecimal salePrice;
    private BigDecimal purchasePrice;
    private Integer safeStock;
    private Integer status;
    private String remark;
}
