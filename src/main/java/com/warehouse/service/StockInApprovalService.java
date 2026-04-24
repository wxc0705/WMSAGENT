package com.warehouse.service;

import com.warehouse.entity.StockInApproval;

import java.util.List;

public interface StockInApprovalService {
    List<StockInApproval> list();

    StockInApproval getById(Long id);

    StockInApproval getByStockInId(Long stockInId);

    void add(StockInApproval stockInApproval);

    void update(StockInApproval stockInApproval);

    void delete(Long id);
}
