package com.warehouse.entity;

import lombok.Data;

import java.util.Date;

@Data
public class StockInApproval {
    private Long id;
    private Long stockInId;
    private Long approverId;
    private String approvalStatus;
    private Date approvalTime;
    private String approvalComment;
    private Date createTime;


}
