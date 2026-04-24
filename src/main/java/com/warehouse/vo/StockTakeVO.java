package com.warehouse.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class StockTakeVO {
    private Long id;
    private String takeNo;
    private Long warehouseId;
    private String warehouseName;
    private String status;
    private LocalDateTime createTime;
    private List<StockTakeItemVO> items;
}
