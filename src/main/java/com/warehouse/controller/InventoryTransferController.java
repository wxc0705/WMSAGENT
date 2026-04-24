package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.entity.InventoryTransfer;
import com.warehouse.entity.InventoryTransferItem;
import com.warehouse.service.InventoryTransferService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/inventory/transfer")
public class InventoryTransferController {

    @Resource
    private InventoryTransferService inventoryTransferService;

    @GetMapping("/list")
    public Result<List<InventoryTransfer>> list() {
        return Result.success(inventoryTransferService.list());
    }

    @GetMapping("/get/{id}")
    public Result<InventoryTransferResponse> get(@PathVariable Long id) {
        InventoryTransferResponse response = new InventoryTransferResponse();
        response.setTransfer(inventoryTransferService.getById(id));
        response.setItems(inventoryTransferService.getItemsByTransferId(id));
        return Result.success(response);
    }

    @PostMapping("/add")
    public Result<Void> add(@RequestBody InventoryTransferRequest request, HttpServletRequest servletRequest) {
        Long userId = (Long) servletRequest.getAttribute("userId");
        if (request.getTransfer().getCreateUser() == null) {
            request.getTransfer().setCreateUser(userId);
        }
        inventoryTransferService.add(request.getTransfer(), request.getItems());
        return Result.success();
    }

    @PostMapping("/update")
    public Result<Void> update(@RequestBody InventoryTransfer transfer) {
        inventoryTransferService.update(transfer);
        return Result.success();
    }

    @PostMapping("/finish/{id}")
    public Result<Void> finish(@PathVariable Long id, HttpServletRequest servletRequest) {
        Long userId = (Long) servletRequest.getAttribute("userId");
        inventoryTransferService.finish(id, userId);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        inventoryTransferService.delete(id);
        return Result.success();
    }

    @Data
    static class InventoryTransferResponse {
        private InventoryTransfer transfer;
        private List<InventoryTransferItem> items;
    }

    @Data
    static class InventoryTransferRequest {
        private InventoryTransfer transfer;
        private List<InventoryTransferItem> items;
    }
}
