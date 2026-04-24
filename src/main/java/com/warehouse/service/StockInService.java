package com.warehouse.service;

import com.warehouse.dto.StockInDTO;
import com.warehouse.vo.StockInVO;

import java.util.List;

public interface StockInService {
    void createStockIn(StockInDTO stockInDTO, Long userId);

    List<StockInVO> getStockInList(String search,
                                   String status,
                                   String sourceType,
                                   Long warehouseId,
                                   Long supplierId,
                                   String startDate,
                                   String endDate);

    void confirmStockIn(Long id, Long userId);

    int getTodayInStock();
}
