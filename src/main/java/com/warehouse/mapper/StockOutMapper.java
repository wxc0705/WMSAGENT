package com.warehouse.mapper;

import com.warehouse.entity.StockOut;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface StockOutMapper {
    int insert(StockOut stockOut);

    List<StockOut> findAll();

    List<StockOut> findByCondition(@Param("search") String search,
                                   @Param("status") String status,
                                   @Param("sourceType") String sourceType,
                                   @Param("warehouseId") Long warehouseId,
                                   @Param("customerId") Long customerId,
                                   @Param("startDate") String startDate,
                                   @Param("endDate") String endDate);

    List<StockOut> findPage(@Param("search") String search,
                            @Param("status") String status,
                            @Param("sourceType") String sourceType,
                            @Param("warehouseId") Long warehouseId,
                            @Param("customerId") Long customerId,
                            @Param("startDate") String startDate,
                            @Param("endDate") String endDate,
                            @Param("limit") int limit,
                            @Param("offset") int offset);

    long countByCondition(@Param("search") String search,
                          @Param("status") String status,
                          @Param("sourceType") String sourceType,
                          @Param("warehouseId") Long warehouseId,
                          @Param("customerId") Long customerId,
                          @Param("startDate") String startDate,
                          @Param("endDate") String endDate);

    StockOut findById(@Param("id") Long id);

    int countBySource(@Param("sourceType") String sourceType, @Param("sourceId") Long sourceId);

    int updateStatus(@Param("id") Long id, @Param("status") String status);

    int markConfirming(@Param("id") Long id);

    int updateApproved(@Param("id") Long id, @Param("status") String status, @Param("approveUser") Long approveUser);

    int getTodayOutStock();
}
