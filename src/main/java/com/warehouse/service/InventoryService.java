package com.warehouse.service;

import com.warehouse.entity.Inventory;
import com.warehouse.common.PageResult;
import com.warehouse.vo.InventoryVO;

import java.util.List;

public interface InventoryService {
    List<InventoryVO> getInventoryList(Long productId, Long warehouseId, String search);

    PageResult<InventoryVO> getInventoryPage(Long productId, Long warehouseId, String search, Integer page, Integer pageSize);

    InventoryVO getInventoryById(Long id);

    void addInventory(Inventory inventory);

    void updateInventory(Inventory inventory);

    void deleteInventory(Long id);

    int getTotalStock();
}
