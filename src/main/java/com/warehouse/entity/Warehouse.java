package com.warehouse.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Warehouse {
    private Long id;
    private String warehouseCode;
    private String warehouseName;
    private String warehouseType;
    private String address;
    private String contactPerson;
    private String contactPhone;
    private java.math.BigDecimal areaSize;
    private Integer capacity;
    private Integer sortNo;
    private String remark;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    private Integer locationCount;
    private Integer activeLocationCount;
    private Integer occupiedLocationCount;
    private Integer inventoryRecordCount;
    private Integer productSkuCount;
    private Integer stockNum;
    private Integer lockedNum;
    private Integer availableNum;
    private Integer inboundTotal;
    private Integer outboundTotal;
    private LocalDateTime lastFlowTime;
    private String inventoryStatus;
}
