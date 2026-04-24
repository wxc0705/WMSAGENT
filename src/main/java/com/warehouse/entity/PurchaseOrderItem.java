package com.warehouse.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

@Data
public class PurchaseOrderItem {
    private Long id;
    private Long orderId;
    private Long productId;
    private String productName;
    private String skuCode;
    private String spec;
    private String unit;
    private Integer quantity;
    private BigDecimal unitPrice;
    private BigDecimal subtotal;
    private Integer receivedQty;
    private Integer sortNo;
    private Date createTime;
    private Date updateTime;
    private Integer isDeleted;
}
