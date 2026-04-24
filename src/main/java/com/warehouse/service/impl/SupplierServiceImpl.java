package com.warehouse.service.impl;

import com.warehouse.entity.Supplier;
import com.warehouse.mapper.SupplierMapper;
import com.warehouse.service.SupplierService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SupplierServiceImpl implements SupplierService {

    @Resource
    private SupplierMapper supplierMapper;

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
    public void add(Supplier supplier) {
        if (supplier.getStatus() == null) {
            supplier.setStatus(1);
        }
        supplierMapper.insert(supplier);
    }

    @Override
    public void update(Supplier supplier) {
        supplierMapper.update(supplier);
    }

    @Override
    public void delete(Long id) {
        supplierMapper.delete(id);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
