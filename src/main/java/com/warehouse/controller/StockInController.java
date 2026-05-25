package com.warehouse.controller;

import com.warehouse.common.PageResult;
import com.warehouse.common.Result;
import com.warehouse.dto.StockInDTO;
import com.warehouse.service.StockInService;
import com.warehouse.vo.StockInVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/stockIn")
public class StockInController {

    private final StockInService stockInService;

    public StockInController(StockInService stockInService) {
        this.stockInService = stockInService;
    }

    @PostMapping("/create")
    public Result<Void> create(@Valid @RequestBody StockInDTO stockInDTO, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        stockInService.createStockIn(stockInDTO, userId);
        return Result.success();
    }

    @GetMapping("/list")
    public Result<?> list(@RequestParam(required = false) String search,
                                        @RequestParam(required = false) String status,
                                        @RequestParam(required = false) String sourceType,
                                        @RequestParam(required = false) Long warehouseId,
                                        @RequestParam(required = false) Long supplierId,
                                        @RequestParam(required = false) String startDate,
                                        @RequestParam(required = false) String endDate,
                                        @RequestParam(required = false) Integer page,
                                        @RequestParam(required = false) Integer pageSize) {
        if (PageResult.isPaged(page, pageSize)) {
            return Result.success(stockInService.getStockInPage(search, status, sourceType, warehouseId, supplierId, startDate, endDate, page, pageSize));
        }
        List<StockInVO> stockIns = stockInService.getStockInList(search, status, sourceType, warehouseId, supplierId, startDate, endDate);
        return Result.success(stockIns);
    }

    @PostMapping("/confirm/{id}")
    public Result<Void> confirm(@PathVariable Long id, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        stockInService.confirmStockIn(id, userId);
        return Result.success();
    }
}
