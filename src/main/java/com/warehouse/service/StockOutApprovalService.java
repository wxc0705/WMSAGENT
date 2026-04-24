package com.warehouse.service;

import com.warehouse.entity.StockOutApproval;

import java.util.List;

public interface StockOutApprovalService {
    List<StockOutApproval> list();

    StockOutApproval getById(Long id);

    StockOutApproval getByStockOutId(Long stockOutId);

    void add(StockOutApproval stockOutApproval);

    void update(StockOutApproval stockOutApproval);

    void delete(Long id);
}
