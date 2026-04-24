package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.entity.StockInApproval;
import com.warehouse.service.StockInApprovalService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/stockIn/approval")
public class StockInApprovalController {

    @Resource
    private StockInApprovalService stockInApprovalService;

    @GetMapping("/list")
    public Result list() {
        List<StockInApproval> approvals = stockInApprovalService.list();
        return Result.success(approvals);
    }

    @GetMapping("/get/{id}")
    public Result get(@PathVariable Long id) {
        StockInApproval approval = stockInApprovalService.getById(id);
        return Result.success(approval);
    }

    @GetMapping("/getByStockInId/{stockInId}")
    public Result getByStockInId(@PathVariable Long stockInId) {
        StockInApproval approval = stockInApprovalService.getByStockInId(stockInId);
        return Result.success(approval);
    }

    @PostMapping("/add")
    public Result add(@RequestBody StockInApproval approval) {
        stockInApprovalService.add(approval);
        return Result.success();
    }

    @PostMapping("/update")
    public Result update(@RequestBody StockInApproval approval) {
        stockInApprovalService.update(approval);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Long id) {
        stockInApprovalService.delete(id);
        return Result.success();
    }
}
