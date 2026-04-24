package com.warehouse.vo;

import lombok.Data;

@Data
public class StockTakeItemVO {
    private Long id;
    private Long productId;
    private String productName;
    private String skuCode;
    private Long locationId;
    private String locationCode;
    private Integer systemStock;
    private Integer realStock;
    private Integer diffNum;
}
