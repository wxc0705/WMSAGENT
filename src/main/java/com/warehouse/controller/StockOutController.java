package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.dto.StockOutDTO;
import com.warehouse.service.StockOutService;
import com.warehouse.vo.StockOutVO;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/stockOut")
public class StockOutController {

    @Autowired
    private StockOutService stockOutService;

    @PostMapping("/create")
    public Result<Void> create(@RequestBody StockOutDTO stockOutDTO, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        stockOutService.createStockOut(stockOutDTO, userId);
        return Result.success();
    }

    @GetMapping("/list")
    public Result<List<StockOutVO>> list() {
        List<StockOutVO> stockOuts = stockOutService.getStockOutList();
        return Result.success(stockOuts);
    }

    @PostMapping("/confirm/{id}")
    public Result<Void> confirm(@PathVariable Long id, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        stockOutService.confirmStockOut(id, userId);
        return Result.success();
    }
}
