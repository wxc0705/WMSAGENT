package com.warehouse.mapper;

import com.warehouse.entity.StockInApproval;

import java.util.List;

public interface StockInApprovalMapper {
    List<StockInApproval> selectAll();

    StockInApproval selectById(Long id);

    StockInApproval selectByStockInId(Long stockInId);

    int insert(StockInApproval stockInApproval);

    int update(StockInApproval stockInApproval);

    int delete(Long id);
}
