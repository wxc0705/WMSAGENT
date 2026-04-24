package com.warehouse.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

@Data
public class Supplier {
    private Long id;
    private String supplierCode;
    private String supplierName;
    private String supplierType;
    private String supplierLevel;
    private String settlementMethod;
    private String contactPerson;
    private String contactPhone;
    private String email;
    private String taxNo;
    private String bankName;
    private String bankAccount;
    private String address;
    private Integer status;
    private Date lastSupplyTime;
    private String remark;
    private Date createTime;
    private Date updateTime;

    private Integer purchaseOrderCount;
    private BigDecimal purchaseAmount;
}
