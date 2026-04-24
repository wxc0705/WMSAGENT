package com.warehouse.dto;

import lombok.Data;

import java.util.List;

@Data
public class StockInDTO {
    private String sourceType;
    private Long sourceId;
    private Long warehouseId;
    private Long supplierId;
    private String supplier;
    private String remark;
    private List<StockInItemDTO> items;
}
