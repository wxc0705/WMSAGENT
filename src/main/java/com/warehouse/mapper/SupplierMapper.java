package com.warehouse.mapper;

import com.warehouse.entity.Supplier;
import org.apache.ibatis.annotations.Param;

import java.util.List;


public interface SupplierMapper {
    List<Supplier> selectAll();

    List<Supplier> selectByCondition(@Param("search") String search,
                                     @Param("status") Integer status,
                                     @Param("supplierType") String supplierType,
                                     @Param("supplierLevel") String supplierLevel,
                                     @Param("settlementMethod") String settlementMethod,
                                     @Param("supplyStartDate") String supplyStartDate,
                                     @Param("supplyEndDate") String supplyEndDate);

    Supplier selectById(Long id);

    int updateSupplierCode(@Param("id") Long id, @Param("supplierCode") String supplierCode);

    int insert(Supplier supplier);

    int update(Supplier supplier);

    int delete(Long id);
}
