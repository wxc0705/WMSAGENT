package com.warehouse.service;

import com.warehouse.entity.Supplier;

import java.util.List;

public interface SupplierService {
    List<Supplier> list(String search,
                        Integer status,
                        String supplierType,
                        String supplierLevel,
                        String settlementMethod,
                        String supplyStartDate,
                        String supplyEndDate);

    Supplier getById(Long id);

    void add(Supplier supplier);

    void update(Supplier supplier);

    void delete(Long id);
}
