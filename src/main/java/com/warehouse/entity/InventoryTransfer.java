package com.warehouse.entity;

import lombok.Data;

import java.util.Date;

@Data
public class InventoryTransfer {
    private Long id;
    private String transferNo;
    private Date transferDate;
    private String status;
    private Integer totalNum;
    private String remark;
    private Long createUser;
    private Long approveUser;
    private Date approveTime;
    private Date createTime;
    private Date updateTime;

    private String createUserName;
    private String approveUserName;
    private Integer itemCount;
    private Integer transferQuantity;
    private String fromWarehouseNames;
    private String toWarehouseNames;
    private String productNames;
}
