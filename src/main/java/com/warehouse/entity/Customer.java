package com.warehouse.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

@Data
public class Customer {
    private Long id;
    private String customerCode;
    private String customerName;
    private String customerLevel;
    private String industryType;
    private String contactPerson;
    private String contactPhone;
    private String email;
    private BigDecimal creditLimit;
    private String address;
    private Integer status;
    private Date lastOrderTime;
    private String remark;
    private Date createTime;
    private Date updateTime;

    private String activityStatus;
    private Integer orderCount;
    private BigDecimal totalSalesAmount;
    private BigDecimal averageOrderAmount;
}
