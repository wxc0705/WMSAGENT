package com.warehouse.service;

import com.warehouse.dto.StockOutDTO;
import com.warehouse.vo.StockOutVO;

import java.util.List;

public interface StockOutService {
    void createStockOut(StockOutDTO stockOutDTO, Long userId);

    List<StockOutVO> getStockOutList(String search,
                                     String status,
                                     String sourceType,
                                     Long warehouseId,
                                     Long customerId,
                                     String startDate,
                                     String endDate);

    void confirmStockOut(Long id, Long userId);

    int getTodayOutStock();
}
