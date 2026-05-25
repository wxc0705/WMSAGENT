package com.warehouse.mapper;

import com.warehouse.entity.InventoryFlow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface InventoryFlowMapper {
    int insert(InventoryFlow inventoryFlow);

    List<InventoryFlow> findByCondition(@Param("bizType") String bizType,
                                        @Param("productId") Long productId,
                                        @Param("warehouseId") Long warehouseId,
                                        @Param("startDate") String startDate,
                                        @Param("endDate") String endDate);

    List<InventoryFlow> findPage(@Param("bizType") String bizType,
                                 @Param("productId") Long productId,
                                 @Param("warehouseId") Long warehouseId,
                                 @Param("startDate") String startDate,
                                 @Param("endDate") String endDate,
                                 @Param("limit") int limit,
                                 @Param("offset") int offset);

    long countByCondition(@Param("bizType") String bizType,
                          @Param("productId") Long productId,
                          @Param("warehouseId") Long warehouseId,
                          @Param("startDate") String startDate,
                          @Param("endDate") String endDate);
}
