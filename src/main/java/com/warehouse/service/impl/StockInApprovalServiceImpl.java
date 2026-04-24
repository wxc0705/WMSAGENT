package com.warehouse.service.impl;

import com.warehouse.entity.StockInApproval;
import com.warehouse.mapper.StockInApprovalMapper;
import com.warehouse.service.StockInApprovalService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class StockInApprovalServiceImpl implements StockInApprovalService {

    @Resource
    private StockInApprovalMapper stockInApprovalMapper;

    @Override
    public List<StockInApproval> list() {
        return stockInApprovalMapper.selectAll();
    }

    @Override
    public StockInApproval getById(Long id) {
        return stockInApprovalMapper.selectById(id);
    }

    @Override
    public StockInApproval getByStockInId(Long stockInId) {
        return stockInApprovalMapper.selectByStockInId(stockInId);
    }

    @Override
    public void add(StockInApproval stockInApproval) {
        stockInApprovalMapper.insert(stockInApproval);
    }

    @Override
    public void update(StockInApproval stockInApproval) {
        stockInApprovalMapper.update(stockInApproval);
    }

    @Override
    public void delete(Long id) {
        stockInApprovalMapper.delete(id);
    }
}
