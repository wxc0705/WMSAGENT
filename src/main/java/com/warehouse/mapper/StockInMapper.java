package com.warehouse.mapper;

import com.warehouse.entity.StockIn;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface StockInMapper {
    int insert(StockIn stockIn);

    List<StockIn> findAll();

    List<StockIn> findByCondition(@Param("search") String search,
                                  @Param("status") String status,
                                  @Param("sourceType") String sourceType,
                                  @Param("warehouseId") Long warehouseId,
                                  @Param("supplierId") Long supplierId,
                                  @Param("startDate") String startDate,
                                  @Param("endDate") String endDate);

    List<StockIn> findPage(@Param("search") String search,
                           @Param("status") String status,
                           @Param("sourceType") String sourceType,
                           @Param("warehouseId") Long warehouseId,
                           @Param("supplierId") Long supplierId,
                           @Param("startDate") String startDate,
                           @Param("endDate") String endDate,
                           @Param("limit") int limit,
                           @Param("offset") int offset);

    long countByCondition(@Param("search") String search,
                          @Param("status") String status,
                          @Param("sourceType") String sourceType,
                          @Param("warehouseId") Long warehouseId,
                          @Param("supplierId") Long supplierId,
                          @Param("startDate") String startDate,
                          @Param("endDate") String endDate);

    StockIn findById(@Param("id") Long id);

    int countBySource(@Param("sourceType") String sourceType, @Param("sourceId") Long sourceId);

    int updateStatus(@Param("id") Long id, @Param("status") String status);

    int markConfirming(@Param("id") Long id);

    int updateApproved(@Param("id") Long id, @Param("status") String status, @Param("approveUser") Long approveUser);

    int getTodayInStock();
}
