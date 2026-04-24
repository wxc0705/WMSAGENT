package com.warehouse.service.impl;

import com.warehouse.entity.StockOutApproval;
import com.warehouse.mapper.StockOutApprovalMapper;
import com.warehouse.service.StockOutApprovalService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class StockOutApprovalServiceImpl implements StockOutApprovalService {

    @Resource
    private StockOutApprovalMapper stockOutApprovalMapper;

    @Override
    public List<StockOutApproval> list() {
        return stockOutApprovalMapper.selectAll();
    }

    @Override
    public StockOutApproval getById(Long id) {
        return stockOutApprovalMapper.selectById(id);
    }

    @Override
    public StockOutApproval getByStockOutId(Long stockOutId) {
        return stockOutApprovalMapper.selectByStockOutId(stockOutId);
    }

    @Override
    public void add(StockOutApproval stockOutApproval) {
        stockOutApprovalMapper.insert(stockOutApproval);
    }

    @Override
    public void update(StockOutApproval stockOutApproval) {
        stockOutApprovalMapper.update(stockOutApproval);
    }

    @Override
    public void delete(Long id) {
        stockOutApprovalMapper.delete(id);
    }
}
