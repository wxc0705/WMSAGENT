package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.entity.Product;
import com.warehouse.entity.SalesOrder;
import com.warehouse.entity.SalesOrderItem;
import com.warehouse.mapper.*;
import com.warehouse.service.SalesOrderService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class SalesOrderServiceImpl implements SalesOrderService {

    @Resource
    private SalesOrderMapper salesOrderMapper;

    @Resource
    private SalesOrderItemMapper salesOrderItemMapper;

    @Resource
    private ProductMapper productMapper;

    @Resource
    private CustomerMapper customerMapper;

    @Resource
    private WarehouseMapper warehouseMapper;

    @Override
    public List<SalesOrder> list() {
        return salesOrderMapper.selectAll();
    }

    @Override
    public SalesOrder getById(Long id) {
        return salesOrderMapper.selectById(id);
    }

    @Override
    public List<SalesOrderItem> getItemsByOrderId(Long orderId) {
        return salesOrderItemMapper.selectByOrderId(orderId);
    }

    @Override
    @Transactional
    public void add(SalesOrder salesOrder, List<SalesOrderItem> items) {
        validateOrder(salesOrder, items);
        if (salesOrder.getOrderNo() == null || salesOrder.getOrderNo().isBlank()) {
            salesOrder.setOrderNo(generateOrderNo());
        }
        if (salesOrder.getStatus() == null || salesOrder.getStatus().isBlank()) {
            salesOrder.setStatus("PENDING");
        }
        if (salesOrder.getOutStatus() == null || salesOrder.getOutStatus().isBlank()) {
            salesOrder.setOutStatus("NOT_OUT");
        }
        salesOrder.setTotalAmount(calculateTotal(items));
        salesOrder.setUpdateUser(salesOrder.getCreateUser());
        salesOrderMapper.insert(salesOrder);

        int sortNo = 1;
        for (SalesOrderItem item : items) {
            item.setOrderId(salesOrder.getId());
            fillItemSnapshot(item);
            item.setSubtotal(item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
            item.setShippedQty(0);
            if (item.getSortNo() == null) {
                item.setSortNo(sortNo++);
            }
            salesOrderItemMapper.insert(item);
        }
    }

    @Override
    @Transactional
    public void update(SalesOrder salesOrder) {
        SalesOrder oldOrder = salesOrderMapper.selectById(salesOrder.getId());
        if (oldOrder == null) {
            throw new BusinessException("销售单不存在");
        }
        if (!"PENDING".equals(oldOrder.getStatus()) && !"REJECTED".equals(oldOrder.getStatus())) {
            throw new BusinessException("只有待审批或已驳回的销售单可以修改");
        }
        salesOrderMapper.update(salesOrder);
    }

    @Override
    @Transactional
    public void audit(Long id, String status, Long auditUser, String auditRemark) {
        SalesOrder order = salesOrderMapper.selectById(id);
        if (order == null) {
            throw new BusinessException("销售单不存在");
        }
        if (!"PENDING".equals(order.getStatus())) {
            throw new BusinessException("只有待审批销售单可以审核");
        }
        if (!"APPROVED".equals(status) && !"REJECTED".equals(status)) {
            throw new BusinessException("审核状态只能是 APPROVED 或 REJECTED");
        }
        salesOrderMapper.audit(id, status, auditUser, auditRemark);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        SalesOrder order = salesOrderMapper.selectById(id);
        if (order == null) {
            throw new BusinessException("销售单不存在");
        }
        if (!"PENDING".equals(order.getStatus()) && !"REJECTED".equals(order.getStatus()) && !"CANCELLED".equals(order.getStatus())) {
            throw new BusinessException("已审批或已出库的销售单不能删除");
        }
        salesOrderMapper.delete(id);
    }

    private void validateOrder(SalesOrder salesOrder, List<SalesOrderItem> items) {
        if (salesOrder == null) {
            throw new BusinessException("销售单不能为空");
        }
        if (salesOrder.getCustomerId() == null || customerMapper.selectById(salesOrder.getCustomerId()) == null) {
            throw new BusinessException("客户不存在");
        }
        if (salesOrder.getWarehouseId() == null || warehouseMapper.findById(salesOrder.getWarehouseId()) == null) {
            throw new BusinessException("出库仓库不存在");
        }
        if (items == null || items.isEmpty()) {
            throw new BusinessException("销售明细不能为空");
        }
        for (SalesOrderItem item : items) {
            if (item.getProductId() == null || productMapper.findById(item.getProductId()) == null) {
                throw new BusinessException("商品不存在");
            }
            if (item.getQuantity() == null || item.getQuantity() <= 0) {
                throw new BusinessException("销售数量必须大于 0");
            }
            if (item.getUnitPrice() == null || item.getUnitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new BusinessException("销售单价不能小于 0");
            }
        }
    }

    private void fillItemSnapshot(SalesOrderItem item) {
        Product product = productMapper.findById(item.getProductId());
        item.setProductName(product.getProductName());
        item.setSkuCode(product.getSkuCode());
        item.setSpec(product.getSpec());
        item.setUnit(product.getUnit());
    }

    private BigDecimal calculateTotal(List<SalesOrderItem> items) {
        BigDecimal total = BigDecimal.ZERO;
        for (SalesOrderItem item : items) {
            total = total.add(item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
        }
        return total;
    }

    private String generateOrderNo() {
        return "SO" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
    }
}
