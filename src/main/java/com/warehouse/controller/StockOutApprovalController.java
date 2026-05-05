package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.entity.StockOutApproval;
import com.warehouse.service.StockOutApprovalService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/stockOut/approval")
public class StockOutApprovalController {

    private final StockOutApprovalService stockOutApprovalService;

    public StockOutApprovalController(StockOutApprovalService stockOutApprovalService) {
        this.stockOutApprovalService = stockOutApprovalService;
    }

    @GetMapping("/list")
    public Result<List<StockOutApproval>> list() {
        List<StockOutApproval> approvals = stockOutApprovalService.list();
        return Result.success(approvals);
    }

    @GetMapping("/get/{id}")
    public Result<StockOutApproval> get(@PathVariable Long id) {
        StockOutApproval approval = stockOutApprovalService.getById(id);
        return Result.success(approval);
    }

    @GetMapping("/getByStockOutId/{stockOutId}")
    public Result<StockOutApproval> getByStockOutId(@PathVariable Long stockOutId) {
        StockOutApproval approval = stockOutApprovalService.getByStockOutId(stockOutId);
        return Result.success(approval);
    }

    @PostMapping("/add")
    public Result<Void> add(@Valid @RequestBody StockOutApproval approval) {
        stockOutApprovalService.add(approval);
        return Result.success();
    }

    @PostMapping("/update")
    public Result<Void> update(@Valid @RequestBody StockOutApproval approval) {
        stockOutApprovalService.update(approval);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        stockOutApprovalService.delete(id);
        return Result.success();
    }
}
