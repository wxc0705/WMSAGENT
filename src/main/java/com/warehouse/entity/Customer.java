package com.warehouse.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

@Data
public class Customer {
    private Long id; // 客户id
    private String customerCode;    // 客户编码
    private String customerName;    // 客户名称
    private String customerLevel;   // 客户等级
    private String industryType;    // 行业类型
    private String contactPerson;   // 联系人
    private String contactPhone;    // 联系电话
    private String email;           // 邮箱
    private BigDecimal creditLimit; // 信用额度
    private String address;         // 地址
    private Integer status;         // 状态
    private Date lastOrderTime;     // 最后一次下单时间
    private String remark;          // 备注
    private Date createTime;        // 创建时间
    private Date updateTime;        // 更新时间

    private String activityStatus;  // 活动状态
    private Integer orderCount;     // 订单数量
    private BigDecimal totalSalesAmount; // 总销售额
    private BigDecimal averageOrderAmount;  // 平均订单金额
}
