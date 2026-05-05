package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.entity.StockOutApproval;
import com.warehouse.mapper.StockOutApprovalMapper;
import com.warehouse.service.StockOutApprovalService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class StockOutApprovalServiceImpl implements StockOutApprovalService {

    private final StockOutApprovalMapper stockOutApprovalMapper;

    public StockOutApprovalServiceImpl(StockOutApprovalMapper stockOutApprovalMapper) {
        this.stockOutApprovalMapper = stockOutApprovalMapper;
    }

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
    @Transactional
    public void add(StockOutApproval stockOutApproval) {
        if (stockOutApproval.getStockOutId() == null) {
            throw new BusinessException("出库单ID不能为空");
        }
        stockOutApprovalMapper.insert(stockOutApproval);
    }

    @Override
    @Transactional
    public void update(StockOutApproval stockOutApproval) {
        if (stockOutApproval.getStockOutId() == null) {
            throw new BusinessException("出库单ID不能为空");
        }
        stockOutApprovalMapper.update(stockOutApproval);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        stockOutApprovalMapper.delete(id);
    }
}
