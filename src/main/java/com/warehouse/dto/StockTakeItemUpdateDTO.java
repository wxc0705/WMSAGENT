package com.warehouse.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StockTakeItemUpdateDTO {
    @NotNull(message = "盘点明细ID不能为空")
    private Long itemId;
    @NotNull(message = "实盘数量不能为空")
    private Integer realStock;
}
