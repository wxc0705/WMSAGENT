package com.warehouse.mapper;

import com.warehouse.entity.Inventory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface InventoryMapper {
    List<Inventory> findAll(@Param("productId") Long productId, @Param("warehouseId") Long warehouseId);

    List<Inventory> findByCondition(@Param("productId") Long productId,
                                    @Param("warehouseId") Long warehouseId,
                                    @Param("search") String search);

    List<Inventory> findPage(@Param("productId") Long productId,
                             @Param("warehouseId") Long warehouseId,
                             @Param("search") String search,
                             @Param("limit") int limit,
                             @Param("offset") int offset);

    long countByCondition(@Param("productId") Long productId,
                          @Param("warehouseId") Long warehouseId,
                          @Param("search") String search);

    Inventory findByProductAndWarehouse(@Param("productId") Long productId, @Param("warehouseId") Long warehouseId);

    Inventory findByProductWarehouseLocation(@Param("productId") Long productId,
                                             @Param("warehouseId") Long warehouseId,
                                             @Param("locationId") Long locationId);

    Inventory findByWarehouseLocation(@Param("warehouseId") Long warehouseId,
                                      @Param("locationId") Long locationId);

    Inventory findOccupiedByLocationForOtherProduct(@Param("warehouseId") Long warehouseId,
                                                    @Param("locationId") Long locationId,
                                                    @Param("productId") Long productId);

    List<Inventory> findAvailableByProductWarehouse(@Param("productId") Long productId,
                                                    @Param("warehouseId") Long warehouseId);

    List<Inventory> findAvailableByProductExceptWarehouse(@Param("productId") Long productId,
                                                          @Param("excludedWarehouseId") Long excludedWarehouseId);

    int sumAvailableByProduct(@Param("productId") Long productId);

    int insert(Inventory inventory);

    Inventory findById(@Param("id") Long id);

    int updateStock(@Param("id") Long id, @Param("stockNum") Integer stockNum);

    int updateManual(Inventory inventory);

    int addStock(@Param("productId") Long productId, @Param("warehouseId") Long warehouseId, @Param("quantity") Integer quantity);

    int reduceStock(@Param("productId") Long productId, @Param("warehouseId") Long warehouseId, @Param("quantity") Integer quantity);

    int addStockById(@Param("id") Long id, @Param("quantity") Integer quantity);

    int increaseLockedById(@Param("id") Long id, @Param("quantity") Integer quantity);

    int reduceLockedById(@Param("id") Long id, @Param("quantity") Integer quantity);

    int consumeLockedStockById(@Param("id") Long id, @Param("quantity") Integer quantity);

    int reuseEmptyLocationInventory(@Param("id") Long id,
                                    @Param("productId") Long productId,
                                    @Param("stockNum") Integer stockNum);

    int reduceStockById(@Param("id") Long id, @Param("quantity") Integer quantity);

    int deleteById(@Param("id") Long id);

    int getTotalStock();
}
