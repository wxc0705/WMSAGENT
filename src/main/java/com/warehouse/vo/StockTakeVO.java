package com.warehouse.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class StockTakeVO {
    private Long id;
    private String takeNo;
    private Long warehouseId;
    private String warehouseName;
    private String status;
    private Long approveUser;
    private String approveUserName;
    private LocalDateTime approveTime;
    private Long rejectUser;
    private String rejectReason;
    private LocalDateTime rejectTime;
    private LocalDateTime createTime;
    private String createUserName;
    private Integer itemCount;
    private Integer totalSystemStock;
    private Integer totalRealStock;
    private Integer diffCount;
    private Integer profitNum;
    private Integer lossNum;
    private List<StockTakeItemVO> items;
}
