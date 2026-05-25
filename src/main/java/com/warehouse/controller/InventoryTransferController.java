package com.warehouse.controller;

import com.warehouse.common.PageResult;
import com.warehouse.common.Result;
import com.warehouse.dto.SalesTransferRequestDTO;
import com.warehouse.entity.InventoryTransfer;
import com.warehouse.entity.InventoryTransferItem;
import com.warehouse.service.InventoryTransferService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.Data;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/inventory/transfer")
public class InventoryTransferController {

    private final InventoryTransferService inventoryTransferService;

    public InventoryTransferController(InventoryTransferService inventoryTransferService) {
        this.inventoryTransferService = inventoryTransferService;
    }

    @GetMapping("/list")
    public Result<?> list(@RequestParam(required = false) String search,
                                                @RequestParam(required = false) String status,
                                                @RequestParam(required = false) Long warehouseId,
                                                @RequestParam(required = false) String startDate,
                                                @RequestParam(required = false) String endDate,
                                                @RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer pageSize) {
        if (PageResult.isPaged(page, pageSize)) {
            return Result.success(inventoryTransferService.page(search, status, warehouseId, startDate, endDate, page, pageSize));
        }
        return Result.success(inventoryTransferService.list(search, status, warehouseId, startDate, endDate));
    }

    @GetMapping("/get/{id}")
    public Result<InventoryTransferResponse> get(@PathVariable Long id) {
        InventoryTransferResponse response = new InventoryTransferResponse();
        response.setTransfer(inventoryTransferService.getById(id));
        response.setItems(inventoryTransferService.getItemsByTransferId(id));
        return Result.success(response);
    }

    @PostMapping("/add")
    public Result<Void> add(@Valid @RequestBody InventoryTransferRequest request, HttpServletRequest servletRequest) {
        Long userId = (Long) servletRequest.getAttribute("userId");
        if (request.getTransfer().getCreateUser() == null) {
            request.getTransfer().setCreateUser(userId);
        }
        inventoryTransferService.add(request.getTransfer(), request.getItems());
        return Result.success();
    }

    @PostMapping("/request-sales")
    public Result<Void> requestFromSales(@Valid @RequestBody SalesTransferRequestDTO request,
                                         HttpServletRequest servletRequest) {
        Long userId = (Long) servletRequest.getAttribute("userId");
        inventoryTransferService.requestFromSalesOrder(request, userId);
        return Result.success();
    }

    @PostMapping("/update")
    public Result<Void> update(@Valid @RequestBody InventoryTransferRequest request) {
        inventoryTransferService.update(request.getTransfer(), request.getItems());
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
