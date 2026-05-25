package com.warehouse.controller;

import com.warehouse.common.PageResult;
import com.warehouse.common.Result;
import com.warehouse.dto.StockOutDTO;
import com.warehouse.service.StockOutService;
import com.warehouse.vo.StockOutVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/stockOut")
public class StockOutController {

    private final StockOutService stockOutService;

    public StockOutController(StockOutService stockOutService) {
        this.stockOutService = stockOutService;
    }

    @PostMapping("/create")
    public Result<Void> create(@Valid @RequestBody StockOutDTO stockOutDTO, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        stockOutService.createStockOut(stockOutDTO, userId);
        return Result.success();
    }

    @GetMapping("/list")
    public Result<?> list(@RequestParam(required = false) String search,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String sourceType,
                                         @RequestParam(required = false) Long warehouseId,
                                         @RequestParam(required = false) Long customerId,
                                         @RequestParam(required = false) String startDate,
                                         @RequestParam(required = false) String endDate,
                                         @RequestParam(required = false) Integer page,
                                         @RequestParam(required = false) Integer pageSize) {
        if (PageResult.isPaged(page, pageSize)) {
            return Result.success(stockOutService.getStockOutPage(search, status, sourceType, warehouseId, customerId, startDate, endDate, page, pageSize));
        }
        List<StockOutVO> stockOuts = stockOutService.getStockOutList(search, status, sourceType, warehouseId, customerId, startDate, endDate);
        return Result.success(stockOuts);
    }

    @PostMapping("/confirm/{id}")
    public Result<Void> confirm(@PathVariable Long id, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        stockOutService.confirmStockOut(id, userId);
        return Result.success();
    }
}
