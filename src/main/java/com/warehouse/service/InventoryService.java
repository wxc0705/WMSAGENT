package com.warehouse.service;

import com.warehouse.entity.Inventory;
import com.warehouse.vo.InventoryVO;

import java.util.List;

public interface InventoryService {
    List<InventoryVO> getInventoryList(Long productId, Long warehouseId, String search);

    InventoryVO getInventoryById(Long id);

    void addInventory(Inventory inventory);

    void updateInventory(Inventory inventory);

    void deleteInventory(Long id);

    int getTotalStock();
}
