package com.warehouse.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class SalesTransferRequestDTO {
    @NotNull(message = "销售订单ID不能为空")
    private Long salesOrderId;
    @NotNull(message = "转移明细不能为空")
    private List<Item> items;

    @Data
    public static class Item {
        private Long sourceItemId;
        @NotNull(message = "商品ID不能为空")
        private Long productId;
        @NotNull(message = "数量不能为空")
        private Integer quantity;
    }
}
