package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.entity.StockInApproval;
import com.warehouse.mapper.StockInApprovalMapper;
import com.warehouse.service.StockInApprovalService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class StockInApprovalServiceImpl implements StockInApprovalService {

    private final StockInApprovalMapper stockInApprovalMapper;

    public StockInApprovalServiceImpl(StockInApprovalMapper stockInApprovalMapper) {
        this.stockInApprovalMapper = stockInApprovalMapper;
    }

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
    @Transactional
    public void add(StockInApproval stockInApproval) {
        if (stockInApproval.getStockInId() == null) {
            throw new BusinessException("入库单ID不能为空");
        }
        stockInApprovalMapper.insert(stockInApproval);
    }

    @Override
    @Transactional
    public void update(StockInApproval stockInApproval) {
        if (stockInApproval.getStockInId() == null) {
            throw new BusinessException("入库单ID不能为空");
        }
        stockInApprovalMapper.update(stockInApproval);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        stockInApprovalMapper.delete(id);
    }
}
