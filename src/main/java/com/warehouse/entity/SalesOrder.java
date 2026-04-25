package com.warehouse.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

@Data
public class SalesOrder {
    private Long id;
    private String orderNo;
    private Long customerId;
    private Long warehouseId;
    private Date orderDate;
    private BigDecimal totalAmount;
    private String status;
    private String outStatus;
    private String applyOutStatus;
    private Date applyOutTime;
    private Long applyOutUser;
    private String transferApplyStatus;
    private Long transferId;
    private String transferNo;
    private String remark;
    private Long createUser;
    private Long auditUser;
    private Date auditTime;
    private String auditRemark;
    private Date createTime;
    private Long updateUser;
    private Date updateTime;
    private Integer isDeleted;

    private String customerName;
    private String warehouseName;
    private String createUserName;
    private String auditUserName;
    private Integer itemCount;
    private Integer totalQuantity;
    private Integer shippedQuantity;
}
