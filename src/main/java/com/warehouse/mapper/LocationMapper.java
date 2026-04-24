package com.warehouse.mapper;

import com.warehouse.entity.Location;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface LocationMapper {
    List<Location> findAll(@Param("warehouseId") Long warehouseId,
                           @Param("search") String search,
                           @Param("status") Integer status,
                           @Param("occupancyStatus") String occupancyStatus,
                           @Param("productSearch") String productSearch,
                           @Param("minStock") Integer minStock,
                           @Param("maxStock") Integer maxStock,
                           @Param("flowStartDate") String flowStartDate,
                           @Param("flowEndDate") String flowEndDate);

    List<Location> findByWarehouseId(@Param("warehouseId") Long warehouseId);

    Location findById(@Param("id") Long id);

    Location findByCode(@Param("locationCode") String locationCode);

    int insert(Location location);

    int update(Location location);

    int delete(@Param("id") Long id);

    int countInventoryByLocationId(@Param("id") Long id);
}
