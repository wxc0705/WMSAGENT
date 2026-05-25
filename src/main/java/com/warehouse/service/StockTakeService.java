package com.warehouse.service;

import com.warehouse.common.PageResult;
import com.warehouse.dto.StockTakeDTO;
import com.warehouse.dto.StockTakeItemUpdateDTO;
import com.warehouse.vo.StockTakeVO;

import java.util.List;

public interface StockTakeService {
    void createStockTake(StockTakeDTO stockTakeDTO, Long userId);

    void updateStockTakeItem(StockTakeItemUpdateDTO updateDTO);

    void approveStockTake(Long id, Long userId);

    void rejectStockTake(Long id, Long userId, String reason);

    void finishStockTake(Long id, Long userId);

    List<StockTakeVO> getStockTakeList(String search,
                                       String status,
                                       Long warehouseId,
                                       String startDate,
                                       String endDate);

    PageResult<StockTakeVO> getStockTakePage(String search,
                                             String status,
                                             Long warehouseId,
                                             String startDate,
                                             String endDate,
                                             Integer page,
                                             Integer pageSize);
}
