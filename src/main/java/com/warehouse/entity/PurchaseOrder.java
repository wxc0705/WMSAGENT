package com.warehouse.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

@Data
public class PurchaseOrder {
    private Long id;
    private String orderNo;
    private Long supplierId;
    private Long warehouseId;
    private Date orderDate;
    private Date expectedArrivalDate;
    private BigDecimal totalAmount;
    private String status;
    private String inStatus;
    private String applyInStatus;
    private Date applyInTime;
    private Long applyInUser;
    private String remark;
    private Long createUser;
    private Long auditUser;
    private Date auditTime;
    private String auditRemark;
    private Date createTime;
    private Long updateUser;
    private Date updateTime;
    private Integer isDeleted;

    private String supplierName;
    private String warehouseName;
    private String createUserName;
    private String auditUserName;
    private Integer itemCount;
    private Integer totalQuantity;
    private Integer receivedQuantity;
}
