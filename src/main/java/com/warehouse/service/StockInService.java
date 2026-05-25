package com.warehouse.service;

import com.warehouse.dto.StockInDTO;
import com.warehouse.common.PageResult;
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

    PageResult<StockInVO> getStockInPage(String search,
                                         String status,
                                         String sourceType,
                                         Long warehouseId,
                                         Long supplierId,
                                         String startDate,
                                         String endDate,
                                         Integer page,
                                         Integer pageSize);

    void confirmStockIn(Long id, Long userId);

    int getTodayInStock();
}
