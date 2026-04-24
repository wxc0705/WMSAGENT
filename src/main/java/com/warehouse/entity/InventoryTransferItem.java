package com.warehouse.entity;

import lombok.Data;

@Data
public class InventoryTransferItem {
    private Long id;
    private Long transferId;
    private Long productId;
    private String productName;
    private String skuCode;
    private String spec;
    private String unit;
    private Integer quantity;
    private Long fromWarehouseId;
    private Long fromLocationId;
    private Long toWarehouseId;
    private Long toLocationId;

}
