package com.warehouse.mapper;

import com.warehouse.entity.StockTake;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface StockTakeMapper {
    int insert(StockTake stockTake);

    List<StockTake> findAll();

    List<StockTake> findByCondition(@Param("search") String search,
                                    @Param("status") String status,
                                    @Param("warehouseId") Long warehouseId,
                                    @Param("startDate") String startDate,
                                    @Param("endDate") String endDate);

    List<StockTake> findPage(@Param("search") String search,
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

    StockTake findById(@Param("id") Long id);

    int markConfirming(@Param("id") Long id);

    int markApproved(@Param("id") Long id, @Param("approveUser") Long approveUser);

    int reject(@Param("id") Long id, @Param("rejectUser") Long rejectUser,
               @Param("rejectReason") String rejectReason);

    int updateStatus(@Param("id") Long id, @Param("status") String status);
}
