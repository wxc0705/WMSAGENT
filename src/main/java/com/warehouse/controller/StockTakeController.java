package com.warehouse.controller;

import com.warehouse.common.PageResult;
import com.warehouse.common.Result;
import com.warehouse.dto.StockTakeDTO;
import com.warehouse.dto.StockTakeItemUpdateDTO;
import com.warehouse.service.StockTakeService;
import com.warehouse.vo.StockTakeVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/stockTake")
public class StockTakeController {

    private final StockTakeService stockTakeService;

    public StockTakeController(StockTakeService stockTakeService) {
        this.stockTakeService = stockTakeService;
    }

    @PostMapping("/create")
    public Result<Void> create(@Valid @RequestBody StockTakeDTO stockTakeDTO, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        stockTakeService.createStockTake(stockTakeDTO, userId);
        return Result.success();
    }

    @PostMapping("/updateItem")
    public Result<Void> updateItem(@Valid @RequestBody StockTakeItemUpdateDTO updateDTO) {
        stockTakeService.updateStockTakeItem(updateDTO);
        return Result.success();
    }

    @PostMapping("/approve/{id}")
    public Result<Void> approve(@PathVariable Long id, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        stockTakeService.approveStockTake(id, userId);
        return Result.success();
    }

    @PostMapping("/reject/{id}")
    public Result<Void> reject(@PathVariable Long id, @RequestParam String reason, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        stockTakeService.rejectStockTake(id, userId, reason);
        return Result.success();
    }

    @PostMapping("/finish/{id}")
    public Result<Void> finish(@PathVariable Long id, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        stockTakeService.finishStockTake(id, userId);
        return Result.success();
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
            return Result.success(stockTakeService.getStockTakePage(search, status, warehouseId, startDate, endDate, page, pageSize));
        }
        List<StockTakeVO> stockTakes = stockTakeService.getStockTakeList(search, status, warehouseId, startDate, endDate);
        return Result.success(stockTakes);
    }
}
