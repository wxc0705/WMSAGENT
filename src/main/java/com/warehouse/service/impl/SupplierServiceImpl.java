package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.entity.Supplier;
import com.warehouse.mapper.PurchaseOrderMapper;
import com.warehouse.mapper.SupplierMapper;
import com.warehouse.service.BusinessNoGenerator;
import com.warehouse.service.SupplierService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SupplierServiceImpl implements SupplierService {

    private static final String SUPPLIER_CODE_PREFIX = "GYS";

    private final SupplierMapper supplierMapper;
    private final PurchaseOrderMapper purchaseOrderMapper;
    private final BusinessNoGenerator businessNoGenerator;

    public SupplierServiceImpl(SupplierMapper supplierMapper, PurchaseOrderMapper purchaseOrderMapper, BusinessNoGenerator businessNoGenerator) {
        this.supplierMapper = supplierMapper;
        this.purchaseOrderMapper = purchaseOrderMapper;
        this.businessNoGenerator = businessNoGenerator;
    }

    @Override
    public List<Supplier> list(String search,
                               Integer status,
                               String supplierType,
                               String supplierLevel,
                               String settlementMethod,
                               String supplyStartDate,
                               String supplyEndDate) {
        if (isBlank(search)
                && status == null
                && isBlank(supplierType)
                && isBlank(supplierLevel)
                && isBlank(settlementMethod)
                && isBlank(supplyStartDate)
                && isBlank(supplyEndDate)) {
            return supplierMapper.selectAll();
        }
        return supplierMapper.selectByCondition(search, status, supplierType, supplierLevel, settlementMethod, supplyStartDate, supplyEndDate);
    }

    @Override
    public Supplier getById(Long id) {
        return supplierMapper.selectById(id);
    }

    @Override
    @Transactional
    public void add(Supplier supplier) {
        if (isBlank(supplier.getSupplierName())) {
            throw new BusinessException("供应商名称不能为空");
        }
        if (supplier.getStatus() == null) {
            supplier.setStatus(1);
        }
        supplier.setSupplierCode(businessNoGenerator.next(SUPPLIER_CODE_PREFIX));
        supplierMapper.insert(supplier);
    }

    @Override
    @Transactional
    public void update(Supplier supplier) {
        if (isBlank(supplier.getSupplierName())) {
            throw new BusinessException("供应商名称不能为空");
        }
        supplierMapper.update(supplier);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Supplier supplier = supplierMapper.selectById(id);
        if (supplier == null) {
            throw new BusinessException("供应商不存在");
        }
        long activeOrderCount = purchaseOrderMapper.countByCondition(
                null, null, null, id, null, null, null);
        if (activeOrderCount > 0) {
            throw new BusinessException("该供应商存在关联采购订单，无法删除");
        }
        supplierMapper.delete(id);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
