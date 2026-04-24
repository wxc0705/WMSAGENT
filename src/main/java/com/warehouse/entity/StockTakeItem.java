package com.warehouse.entity;

import lombok.Data;

@Data
public class StockTakeItem {
    private Long id;
    private Long stockTakeId;
    private Long productId;
    private Long locationId;
    private Integer systemStock;
    private Integer realStock;
    private Integer diffNum;
    private String remark;
}
