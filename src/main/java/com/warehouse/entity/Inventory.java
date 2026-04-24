package com.warehouse.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Inventory {
    private Long id;
    private Long productId;
    private Long warehouseId;
    private Long locationId;
    private Integer stockNum;
    private Integer lockedNum;
    private Integer availableNum;
    private LocalDateTime updateTime;
}
