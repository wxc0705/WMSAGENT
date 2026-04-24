package com.warehouse.dto;

import lombok.Data;

@Data
public class StockTakeItemUpdateDTO {
    private Long itemId;
    private Integer realStock;
}
