package com.warehouse.mapper;

import com.warehouse.entity.Warehouse;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface WarehouseMapper {
    List<Warehouse> findAll();

    List<Warehouse> selectByCondition(@Param("search") String search,
                                      @Param("status") Integer status,
                                      @Param("inventoryStatus") String inventoryStatus,
                                      @Param("minStock") Integer minStock,
                                      @Param("maxStock") Integer maxStock,
                                      @Param("minLocationCount") Integer minLocationCount,
                                      @Param("maxLocationCount") Integer maxLocationCount,
                                      @Param("flowStartDate") String flowStartDate,
                                      @Param("flowEndDate") String flowEndDate);

    Warehouse findById(@Param("id") Long id);

    Warehouse findByCode(@Param("warehouseCode") String warehouseCode);

    int updateWarehouseCode(@Param("id") Long id, @Param("warehouseCode") String warehouseCode);

    int insert(Warehouse warehouse);

    int update(Warehouse warehouse);

    int delete(@Param("id") Long id);

    int countLocationByWarehouseId(@Param("id") Long id);

    int countInventoryByWarehouseId(@Param("id") Long id);
}
