package com.warehouse.mapper;

import com.warehouse.entity.InventoryTransfer;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface InventoryTransferMapper {
    List<InventoryTransfer> selectAll();

    List<InventoryTransfer> selectByCondition(@Param("search") String search,
                                              @Param("status") String status,
                                              @Param("warehouseId") Long warehouseId,
                                              @Param("startDate") String startDate,
                                              @Param("endDate") String endDate);

    List<InventoryTransfer> selectPage(@Param("search") String search,
                                       @Param("status") String status,
                                       @Param("warehouseId") Long warehouseId,
                                       @Param("startDate") String startDate,
                                       @Param("endDate") String endDate,
                                       @Param("limit") int limit,
                                       @Param("offset") int offset);

    long countByCondition(@Param("search") String search,
                          @Param("status") String status,
                          @Param("warehouseId") Long warehouseId,
                          @Param("startDate") String startDate,
                          @Param("endDate") String endDate);

    InventoryTransfer selectById(Long id);

    int insert(InventoryTransfer inventoryTransfer);

    int update(InventoryTransfer inventoryTransfer);

    int markExecuting(@Param("id") Long id);

    int finish(@Param("id") Long id, @Param("approveUser") Long approveUser);

    int delete(Long id);
}
