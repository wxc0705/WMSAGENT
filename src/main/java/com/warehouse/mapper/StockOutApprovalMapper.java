package com.warehouse.mapper;

import com.warehouse.entity.StockOutApproval;

import java.util.List;

public interface StockOutApprovalMapper {
    List<StockOutApproval> selectAll();

    StockOutApproval selectById(Long id);

    StockOutApproval selectByStockOutId(Long stockOutId);

    int insert(StockOutApproval stockOutApproval);

    int update(StockOutApproval stockOutApproval);

    int delete(Long id);
}
