package com.warehouse.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class StockTake {
    private Long id;
    private String takeNo;
    private Long warehouseId;
    private String status;
    private Long createUser;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
