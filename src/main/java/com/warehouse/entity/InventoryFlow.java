package com.warehouse.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class InventoryFlow {
    private Long id;
    private String bizType;
    private Long bizId;
    private String sourceNo;
    private Long bizItemId;
    private Long productId;
    private Long warehouseId;
    private Long locationId;
    private Integer changeNum;
    private Integer beforeStock;
    private Integer afterStock;
    private Long operatorId;
    private String remark;
    private LocalDateTime createTime;
}
