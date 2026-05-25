package com.warehouse.controller;

import com.warehouse.common.PageResult;
import com.warehouse.common.Result;
import com.warehouse.entity.Inventory;
import com.warehouse.service.InventoryAlertService;
import com.warehouse.service.InventoryService;
import com.warehouse.vo.InventoryVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

    private final InventoryService inventoryService;
    private final InventoryAlertService inventoryAlertService;

    public InventoryController(InventoryService inventoryService,
                               InventoryAlertService inventoryAlertService) {
        this.inventoryService = inventoryService;
        this.inventoryAlertService = inventoryAlertService;
    }

    @GetMapping("/list")
    public Result<?> list(
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        if (PageResult.isPaged(page, pageSize)) {
            return Result.success(inventoryService.getInventoryPage(productId, warehouseId, search, page, pageSize));
        }
        List<InventoryVO> inventories = inventoryService.getInventoryList(productId, warehouseId, search);
        return Result.success(inventories);
    }

    @GetMapping("/alerts")
    public Result<List<Map<String, Object>>> alerts(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String alertType,
            @RequestParam(required = false) Integer limit) {
        return Result.success(inventoryAlertService.listAlerts(warehouseId, search, alertType, limit));
    }

    @GetMapping("/get/{id}")
    public Result<InventoryVO> get(@PathVariable Long id) {
        return Result.success(inventoryService.getInventoryById(id));
    }

    @PostMapping("/add")
    public Result<Void> add(@Valid @RequestBody Inventory inventory) {
        inventoryService.addInventory(inventory);
        return Result.success();
    }

    @PostMapping("/update")
    public Result<Void> update(@Valid @RequestBody Inventory inventory) {
        inventoryService.updateInventory(inventory);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        inventoryService.deleteInventory(id);
        return Result.success();
    }
}
