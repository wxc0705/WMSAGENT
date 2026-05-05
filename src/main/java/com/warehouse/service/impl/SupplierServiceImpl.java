package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.entity.Supplier;
import com.warehouse.mapper.SupplierMapper;
import com.warehouse.service.SupplierService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class SupplierServiceImpl implements SupplierService {

    private static final String SUPPLIER_CODE_PREFIX = "GYS";
    private static final int SUPPLIER_CODE_WIDTH = 6;
    private static final AtomicLong TEMP_CODE_SEQUENCE = new AtomicLong();

    private final SupplierMapper supplierMapper;

    public SupplierServiceImpl(SupplierMapper supplierMapper) {
        this.supplierMapper = supplierMapper;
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
        insertWithTemporaryCode(supplier);
        assignBusinessCode(supplier);
    }

    private void insertWithTemporaryCode(Supplier supplier) {
        for (int attempt = 1; attempt <= 3; attempt++) {
            supplier.setSupplierCode(generateTemporaryCode());
            try {
                supplierMapper.insert(supplier);
                return;
            } catch (DuplicateKeyException exception) {
                if (attempt == 3) {
                    throw new BusinessException("供应商临时编码生成失败，请重试");
                }
            }
        }
    }

    private void assignBusinessCode(Supplier supplier) {
        if (supplier.getId() == null) {
            throw new BusinessException("供应商编码生成失败，请重试");
        }
        for (int attempt = 0; attempt < 10; attempt++) {
            String supplierCode = formatSupplierCode(supplier.getId(), attempt);
            try {
                supplierMapper.updateSupplierCode(supplier.getId(), supplierCode);
                supplier.setSupplierCode(supplierCode);
                return;
            } catch (DuplicateKeyException exception) {
                if (attempt == 9) {
                    throw new BusinessException("供应商编码生成失败，请重试");
                }
            }
        }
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
        supplierMapper.delete(id);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String generateTemporaryCode() {
        long sequence = TEMP_CODE_SEQUENCE.updateAndGet((value) -> value >= 999999 ? 1 : value + 1);
        return "TMP" + System.currentTimeMillis() + String.format("%06d", sequence);
    }

    private String formatSupplierCode(Long supplierId, int attempt) {
        String baseCode = SUPPLIER_CODE_PREFIX + String.format("%0" + SUPPLIER_CODE_WIDTH + "d", supplierId);
        return attempt == 0 ? baseCode : baseCode + "-" + attempt;
    }
}
