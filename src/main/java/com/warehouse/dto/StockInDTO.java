package com.warehouse.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class StockInDTO {
    private String sourceType;
    private Long sourceId;
    @NotNull(message = "仓库ID不能为空")
    private Long warehouseId;
    private Long supplierId;
    private String supplier;
    private String remark;
    @NotNull(message = "入库明细不能为空")
    private List<StockInItemDTO> items;
}
