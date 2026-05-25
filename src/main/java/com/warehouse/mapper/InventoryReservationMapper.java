package com.warehouse.mapper;

import com.warehouse.entity.InventoryReservation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface InventoryReservationMapper {
    int insert(InventoryReservation reservation);

    int markConsumed(@Param("bizType") String bizType, @Param("bizItemId") Long bizItemId);

    int markReleased(@Param("bizType") String bizType, @Param("bizItemId") Long bizItemId);

    List<InventoryReservation> findByBiz(@Param("bizType") String bizType, @Param("bizId") Long bizId);

    List<InventoryReservation> findLockedByProduct(@Param("productId") Long productId,
                                                    @Param("warehouseId") Long warehouseId);
}
