package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.entity.Inventory;
import com.warehouse.service.InventoryService;
import com.warehouse.vo.InventoryVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

    @Autowired
    private InventoryService inventoryService;

    @GetMapping("/list")
    public Result<List<InventoryVO>> list(
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) String search) {
        List<InventoryVO> inventories = inventoryService.getInventoryList(productId, warehouseId, search);
        return Result.success(inventories);
    }

    @GetMapping("/get/{id}")
    public Result<InventoryVO> get(@PathVariable Long id) {
        return Result.success(inventoryService.getInventoryById(id));
    }

    @PostMapping("/add")
    public Result<Void> add(@RequestBody Inventory inventory) {
        inventoryService.addInventory(inventory);
        return Result.success();
    }

    @PostMapping("/update")
    public Result<Void> update(@RequestBody Inventory inventory) {
        inventoryService.updateInventory(inventory);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        inventoryService.deleteInventory(id);
        return Result.success();
    }
}
