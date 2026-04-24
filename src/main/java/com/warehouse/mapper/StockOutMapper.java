package com.warehouse.mapper;

import com.warehouse.entity.StockOut;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface StockOutMapper {
    int insert(StockOut stockOut);

    List<StockOut> findAll();

    StockOut findById(@Param("id") Long id);

    int countBySource(@Param("sourceType") String sourceType, @Param("sourceId") Long sourceId);

    int updateStatus(@Param("id") Long id, @Param("status") String status);

    int markConfirming(@Param("id") Long id);

    int updateApproved(@Param("id") Long id, @Param("status") String status, @Param("approveUser") Long approveUser);

    int getTodayOutStock();
}
