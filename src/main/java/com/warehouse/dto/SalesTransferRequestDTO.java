package com.warehouse.dto;

import lombok.Data;

import java.util.List;

@Data
public class SalesTransferRequestDTO {
    private Long salesOrderId;
    private List<Item> items;

    @Data
    public static class Item {
        private Long sourceItemId;
        private Long productId;
        private Integer quantity;
    }
}
