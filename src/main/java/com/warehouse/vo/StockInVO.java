package com.warehouse.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class StockInVO {
    private Long id;
    private String inNo;
    private String sourceType;
    private Long sourceId;
    private Long warehouseId;
    private String warehouseName;
    private Long supplierId;
    private String supplier;
    private Integer totalNum;
    private String status;
    private String remark;
    private Long createUser;
    private String createUserName;
    private Long approveUser;
    private LocalDateTime approveTime;
    private LocalDateTime createTime;
    private List<StockInItemVO> items;
}
