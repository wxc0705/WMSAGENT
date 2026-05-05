package com.warehouse.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class StockOutDTO {
    private String sourceType;
    private Long sourceId;
    @NotNull(message = "仓库ID不能为空")
    private Long warehouseId;
    private Long customerId;
    private String customer;
    private String remark;
    @NotNull(message = "出库明细不能为空")
    private List<StockOutItemDTO> items;
}
