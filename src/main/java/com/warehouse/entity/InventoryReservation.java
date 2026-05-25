package com.warehouse.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class InventoryReservation {
    private Long id;
    private String bizType;
    private Long bizId;
    private Long bizItemId;
    private Long inventoryId;
    private Long productId;
    private Long warehouseId;
    private Long locationId;
    private Integer quantity;
    private String status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
