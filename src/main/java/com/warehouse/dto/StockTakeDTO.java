package com.warehouse.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StockTakeDTO {
    @NotNull(message = "仓库ID不能为空")
    private Long warehouseId;
}
