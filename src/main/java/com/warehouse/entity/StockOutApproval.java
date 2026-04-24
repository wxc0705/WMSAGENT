package com.warehouse.entity;

import lombok.Data;

import java.util.Date;

@Data
public class StockOutApproval {
    private Long id;
    private Long stockOutId;
    private Long approverId;
    private String approvalStatus;
    private Date approvalTime;
    private String approvalComment;
    private Date createTime;


}
