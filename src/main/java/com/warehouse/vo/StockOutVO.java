package com.warehouse.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class StockOutVO {
    private Long id;
    private String outNo;
    private String sourceType;
    private Long sourceId;
    private Long warehouseId;
    private String warehouseName;
    private Long customerId;
    private String customer;
    private Integer totalNum;
    private String status;
    private String remark;
    private Long createUser;
    private String createUserName;
    private Long approveUser;
    private LocalDateTime approveTime;
    private LocalDateTime createTime;
    private List<StockOutItemVO> items;
}
