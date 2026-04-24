package com.warehouse.dto;

import lombok.Data;

import java.util.List;

@Data
public class StockOutDTO {
    private String sourceType;
    private Long sourceId;
    private Long warehouseId;
    private Long customerId;
    private String customer;
    private String remark;
    private List<StockOutItemDTO> items;
}
