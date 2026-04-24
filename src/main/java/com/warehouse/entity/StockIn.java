package com.warehouse.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class StockIn {
    private Long id;
    private String inNo;
    private String sourceType;
    private Long sourceId;
    private String sourceNo;
    private Long warehouseId;
    private Long supplierId;
    private String supplier;
    private Integer totalNum;
    private String status;
    private String remark;
    private Long createUser;
    private Long approveUser;
    private LocalDateTime approveTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
